package com.service.teammanagementv2.user.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.dto.UserResponse;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class AvatarService {

    private static final Logger log = LoggerFactory.getLogger(AvatarService.class);
    private static final long MAX_UPLOAD_BYTES = 5L * 1024 * 1024;
    private static final long MAX_PIXELS = 12_000_000L;
    private static final int OUTPUT_SIZE = 512;

    private final UserAccountRepository userRepository;
    private final AuditService auditService;
    private final AvatarStorage avatarStorage;

    public AvatarService(UserAccountRepository userRepository, AuditService auditService, AvatarStorage avatarStorage) {
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.avatarStorage = avatarStorage;
    }

    @Transactional
    public UserResponse upload(CurrentUser actor, MultipartFile upload, Long expectedVersion) {
        UserAccount user = findCurrentUser(actor);
        assertVersion(user, expectedVersion);
        if (upload == null || upload.isEmpty()) {
            throw new BusinessException(ErrorCode.USER_AVATAR_INVALID);
        }
        if (upload.getSize() > MAX_UPLOAD_BYTES) {
            throw new BusinessException(ErrorCode.USER_AVATAR_TOO_LARGE);
        }

        byte[] normalized;
        try {
            byte[] source = upload.getBytes();
            if (source.length > MAX_UPLOAD_BYTES) {
                throw new BusinessException(ErrorCode.USER_AVATAR_TOO_LARGE);
            }
            normalized = normalizeImage(source);
        } catch (BusinessException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.USER_AVATAR_INVALID);
        }

        String nextUrl;
        try {
            nextUrl = avatarStorage.store(normalized);
        } catch (IOException exception) {
            log.warn("Avatar storage is unavailable", exception);
            throw new BusinessException(ErrorCode.USER_AVATAR_STORAGE_UNAVAILABLE);
        }

        String previousUrl = user.getAvatarUrl();
        user.changeAvatar(nextUrl);
        registerCleanup(nextUrl, previousUrl);
        auditService.record(actor.getUserId(), "UPDATE_AVATAR", "USER", user.getId(), null, null, null, null, null);
        userRepository.flush();
        return new UserResponse(user);
    }

    @Transactional
    public UserResponse remove(CurrentUser actor, Long expectedVersion) {
        UserAccount user = findCurrentUser(actor);
        assertVersion(user, expectedVersion);
        String previousUrl = user.getAvatarUrl();
        if (previousUrl == null) {
            return new UserResponse(user);
        }
        user.changeAvatar(null);
        registerCleanup(null, previousUrl);
        auditService.record(actor.getUserId(), "REMOVE_AVATAR", "USER", user.getId(), null, null, null, null, null);
        userRepository.flush();
        return new UserResponse(user);
    }

    private UserAccount findCurrentUser(CurrentUser actor) {
        return userRepository.findByIdWithTeam(actor.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    private void assertVersion(UserAccount user, Long expectedVersion) {
        if (expectedVersion == null || !expectedVersion.equals(user.getVersion())) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
    }

    private byte[] normalizeImage(byte[] source) throws IOException {
        BufferedImage decoded;
        String format;
        Iterator<ImageReader> readers;
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            if (input == null) throw new BusinessException(ErrorCode.USER_AVATAR_INVALID);
            readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new BusinessException(ErrorCode.USER_AVATAR_INVALID);
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                format = reader.getFormatName().toUpperCase(Locale.ROOT);
                if (!format.equals("JPEG") && !format.equals("JPG") && !format.equals("PNG")) {
                    throw new BusinessException(ErrorCode.USER_AVATAR_INVALID);
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) throw new BusinessException(ErrorCode.USER_AVATAR_INVALID);
                if ((long) width * height > MAX_PIXELS) {
                    throw new BusinessException(ErrorCode.USER_AVATAR_TOO_LARGE);
                }
                decoded = reader.read(0);
            } finally {
                reader.dispose();
            }
        }
        if (decoded == null) throw new BusinessException(ErrorCode.USER_AVATAR_INVALID);

        BufferedImage oriented = orient(decoded, format.equals("PNG") ? 1 : readExifOrientation(source));
        int side = Math.min(oriented.getWidth(), oriented.getHeight());
        int left = (oriented.getWidth() - side) / 2;
        int top = (oriented.getHeight() - side) / 2;
        BufferedImage square = new BufferedImage(OUTPUT_SIZE, OUTPUT_SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = square.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, OUTPUT_SIZE, OUTPUT_SIZE);
            graphics.setComposite(AlphaComposite.SrcOver);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.drawImage(oriented, 0, 0, OUTPUT_SIZE, OUTPUT_SIZE,
                    left, top, left + side, top + side, null);
        } finally {
            graphics.dispose();
            oriented.flush();
            decoded.flush();
        }

        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) throw new IOException("JPEG encoder unavailable");
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            if (parameters.canWriteCompressed()) {
                parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                parameters.setCompressionQuality(0.88f);
            }
            writer.write(null, new IIOImage(square, null, null), parameters);
            output.flush();
            return bytes.toByteArray();
        } finally {
            writer.dispose();
            square.flush();
        }
    }

    private BufferedImage orient(BufferedImage source, int orientation) {
        int width = source.getWidth();
        int height = source.getHeight();
        boolean swapDimensions = orientation >= 5 && orientation <= 8;
        BufferedImage result = new BufferedImage(swapDimensions ? height : width,
                swapDimensions ? width : height, BufferedImage.TYPE_INT_ARGB);
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            source.getRGB(0, y, width, 1, row, 0, width);
            for (int x = 0; x < width; x++) {
                int targetX;
                int targetY;
                switch (orientation) {
                    case 2 -> { targetX = width - 1 - x; targetY = y; }
                    case 3 -> { targetX = width - 1 - x; targetY = height - 1 - y; }
                    case 4 -> { targetX = x; targetY = height - 1 - y; }
                    case 5 -> { targetX = y; targetY = x; }
                    case 6 -> { targetX = height - 1 - y; targetY = x; }
                    case 7 -> { targetX = height - 1 - y; targetY = width - 1 - x; }
                    case 8 -> { targetX = y; targetY = width - 1 - x; }
                    default -> { targetX = x; targetY = y; }
                }
                result.setRGB(targetX, targetY, row[x]);
            }
        }
        return result;
    }

    private int readExifOrientation(byte[] jpeg) {
        if (jpeg.length < 4 || unsigned(jpeg[0]) != 0xff || unsigned(jpeg[1]) != 0xd8) return 1;
        int cursor = 2;
        while (cursor + 4 <= jpeg.length) {
            if (unsigned(jpeg[cursor]) != 0xff) return 1;
            while (cursor < jpeg.length && unsigned(jpeg[cursor]) == 0xff) cursor++;
            if (cursor >= jpeg.length) return 1;
            int marker = unsigned(jpeg[cursor++]);
            if (marker == 0xda || marker == 0xd9) return 1;
            if (marker == 0x01 || marker >= 0xd0 && marker <= 0xd7) continue;
            if (cursor + 2 > jpeg.length) return 1;
            int segmentLength = unsigned(jpeg[cursor]) * 256 + unsigned(jpeg[cursor + 1]);
            if (segmentLength < 2 || cursor + segmentLength > jpeg.length) return 1;
            int dataStart = cursor + 2;
            int segmentEnd = cursor + segmentLength;
            if (marker == 0xe1 && dataStart + 14 <= segmentEnd
                    && jpeg[dataStart] == 'E' && jpeg[dataStart + 1] == 'x' && jpeg[dataStart + 2] == 'i'
                    && jpeg[dataStart + 3] == 'f' && jpeg[dataStart + 4] == 0 && jpeg[dataStart + 5] == 0) {
                int orientation = parseTiffOrientation(jpeg, dataStart + 6, segmentEnd);
                if (orientation >= 1 && orientation <= 8) return orientation;
            }
            cursor = segmentEnd;
        }
        return 1;
    }

    private int parseTiffOrientation(byte[] bytes, int start, int end) {
        if (start + 8 > end) return 1;
        boolean littleEndian;
        if (bytes[start] == 'I' && bytes[start + 1] == 'I') littleEndian = true;
        else if (bytes[start] == 'M' && bytes[start + 1] == 'M') littleEndian = false;
        else return 1;
        if (readUnsignedShort(bytes, start + 2, littleEndian, end) != 42) return 1;
        long offset = readUnsignedInt(bytes, start + 4, littleEndian, end);
        if (offset < 8 || offset > end - start) return 1;
        int directory = start + (int) offset;
        int count = readUnsignedShort(bytes, directory, littleEndian, end);
        if (directory + 2L + count * 12L > end) return 1;
        for (int index = 0; index < count; index++) {
            int entry = directory + 2 + index * 12;
            if (readUnsignedShort(bytes, entry, littleEndian, end) == 0x0112
                    && readUnsignedShort(bytes, entry + 2, littleEndian, end) == 3
                    && readUnsignedInt(bytes, entry + 4, littleEndian, end) == 1) {
                return readUnsignedShort(bytes, entry + 8, littleEndian, end);
            }
        }
        return 1;
    }

    private int readUnsignedShort(byte[] bytes, int offset, boolean littleEndian, int end) {
        if (offset < 0 || offset + 2 > end) return 0;
        int first = unsigned(bytes[offset]);
        int second = unsigned(bytes[offset + 1]);
        return littleEndian ? first | second << 8 : first << 8 | second;
    }

    private long readUnsignedInt(byte[] bytes, int offset, boolean littleEndian, int end) {
        if (offset < 0 || offset + 4 > end) return 0;
        long first = unsigned(bytes[offset]);
        long second = unsigned(bytes[offset + 1]);
        long third = unsigned(bytes[offset + 2]);
        long fourth = unsigned(bytes[offset + 3]);
        return littleEndian ? first | second << 8 | third << 16 | fourth << 24
                : first << 24 | second << 16 | third << 8 | fourth;
    }

    private int unsigned(byte value) {
        return value & 0xff;
    }

    private void registerCleanup(String newUrl, String previousUrl) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                avatarStorage.deleteByUrl(previousUrl);
            }

            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED && newUrl != null) {
                    avatarStorage.deleteByUrl(newUrl);
                }
            }
        });
    }
}
