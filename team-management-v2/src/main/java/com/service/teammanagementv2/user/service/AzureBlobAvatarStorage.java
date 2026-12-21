package com.service.teammanagementv2.user.service;

import com.azure.core.util.BinaryData;
import com.azure.core.util.Context;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.models.BlobHttpHeaders;
import com.azure.storage.blob.options.BlobParallelUploadOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@ConditionalOnProperty(name = "app.avatar.storage-type", havingValue = "azure-blob")
public class AzureBlobAvatarStorage implements AvatarStorage {

    private static final Logger log = LoggerFactory.getLogger(AzureBlobAvatarStorage.class);
    private static final String BLOB_PREFIX = "v2/";
    private static final String CONTENT_TYPE_JPEG = "image/jpeg";
    private static final String CACHE_CONTROL = "public, max-age=2592000";
    private static final Pattern MANAGED_BLOB_NAME = Pattern.compile("^v2/([0-9a-fA-F-]{36})\\.jpg$");

    private final BlobContainerClient containerClient;

    public AzureBlobAvatarStorage(BlobContainerClient containerClient) {
        this.containerClient = containerClient;
    }

    @Override
    public String store(byte[] jpegContents) throws IOException {
        String blobName = BLOB_PREFIX + UUID.randomUUID() + ".jpg";
        BlobClient blobClient = containerClient.getBlobClient(blobName);
        BlobHttpHeaders headers = new BlobHttpHeaders()
                .setContentType(CONTENT_TYPE_JPEG)
                .setCacheControl(CACHE_CONTROL);
        BlobParallelUploadOptions options = new BlobParallelUploadOptions(BinaryData.fromBytes(jpegContents))
                .setHeaders(headers);
        try {
            blobClient.uploadWithResponse(options, null, Context.NONE);
            return blobClient.getBlobUrl();
        } catch (RuntimeException exception) {
            throw new IOException("Failed to upload avatar to Azure Blob Storage", exception);
        }
    }

    @Override
    public void deleteByUrl(String avatarUrl) {
        if (avatarUrl == null || avatarUrl.isBlank()) {
            return;
        }
        String containerUrl = containerClient.getBlobContainerUrl();
        if (containerUrl == null || containerUrl.isBlank()) {
            return;
        }
        String baseUrl = containerUrl.endsWith("/") ? containerUrl : containerUrl + "/";
        if (!avatarUrl.startsWith(baseUrl)) {
            return;
        }
        String blobName = avatarUrl.substring(baseUrl.length());
        Matcher matcher = MANAGED_BLOB_NAME.matcher(blobName);
        if (!matcher.matches()) {
            return;
        }
        try {
            UUID.fromString(matcher.group(1));
            containerClient.getBlobClient(blobName).deleteIfExists();
        } catch (RuntimeException exception) {
            log.warn("Unable to remove avatar blob {}", blobName, exception);
        }
    }
}
