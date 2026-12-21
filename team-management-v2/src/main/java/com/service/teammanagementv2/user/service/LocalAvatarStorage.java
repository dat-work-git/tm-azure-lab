package com.service.teammanagementv2.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@ConditionalOnProperty(name = "app.avatar.storage-type", havingValue = "local", matchIfMissing = true)
public class LocalAvatarStorage implements AvatarStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalAvatarStorage.class);
    private static final String URL_PREFIX = "/avatars/v2/";
    private static final Pattern MANAGED_AVATAR_URL = Pattern.compile("^/avatars/v2/([0-9a-fA-F-]{36})\\.jpg$");

    private final Path storageDirectory;

    public LocalAvatarStorage(@Value("${app.avatar.storage-dir:./var/avatars}") String storageDirectory) {
        this.storageDirectory = Path.of(storageDirectory).toAbsolutePath().normalize().resolve("v2").normalize();
    }

    @Override
    public String store(byte[] jpegContents) throws IOException {
        Files.createDirectories(storageDirectory);
        Path temporary = Files.createTempFile(storageDirectory, ".avatar-", ".tmp");
        String fileName = UUID.randomUUID() + ".jpg";
        Path destination = storageDirectory.resolve(fileName).normalize();
        if (!destination.startsWith(storageDirectory)) {
            Files.deleteIfExists(temporary);
            throw new IOException("Invalid avatar path");
        }
        try {
            Files.write(temporary, jpegContents);
            try {
                Files.setPosixFilePermissions(temporary, PosixFilePermissions.fromString("rw-r--r--"));
            } catch (UnsupportedOperationException ignored) {
                // Local filesystems such as Windows may not expose POSIX permissions.
            }
            try {
                Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, destination);
            }
            return URL_PREFIX + fileName;
        } catch (IOException exception) {
            Files.deleteIfExists(temporary);
            throw exception;
        }
    }

    @Override
    public void deleteByUrl(String avatarUrl) {
        if (avatarUrl == null) {
            return;
        }
        Matcher matcher = MANAGED_AVATAR_URL.matcher(avatarUrl);
        if (!matcher.matches()) {
            return;
        }
        try {
            UUID.fromString(matcher.group(1));
            Path candidate = storageDirectory.resolve(matcher.group(1) + ".jpg").normalize();
            if (candidate.startsWith(storageDirectory)) {
                Files.deleteIfExists(candidate);
            }
        } catch (IllegalArgumentException | IOException exception) {
            log.warn("Unable to remove a replaced avatar file", exception);
        }
    }
}
