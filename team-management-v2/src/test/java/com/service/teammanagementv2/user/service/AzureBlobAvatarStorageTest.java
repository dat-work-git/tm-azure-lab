package com.service.teammanagementv2.user.service;

import com.azure.core.util.Context;
import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.options.BlobParallelUploadOptions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AzureBlobAvatarStorageTest {

    private static final String CONTAINER_URL = "https://stdatlearning01.blob.core.windows.net/avatars";

    @Test
    void storeUploadsWithExpectedHeadersAndReturnsBlobUrl() throws Exception {
        BlobContainerClient containerClient = mock(BlobContainerClient.class);
        BlobClient blobClient = mock(BlobClient.class);
        when(containerClient.getBlobClient(anyString())).thenReturn(blobClient);
        when(blobClient.getBlobUrl()).thenReturn(CONTAINER_URL + "/v2/mock.jpg");

        AzureBlobAvatarStorage storage = new AzureBlobAvatarStorage(containerClient);
        byte[] jpeg = new byte[]{10, 20, 30};

        String returnedUrl = storage.store(jpeg);

        assertThat(returnedUrl).isEqualTo(CONTAINER_URL + "/v2/mock.jpg");

        ArgumentCaptor<String> nameCaptor = ArgumentCaptor.forClass(String.class);
        verify(containerClient).getBlobClient(nameCaptor.capture());
        assertThat(nameCaptor.getValue()).matches("^v2/[0-9a-fA-F-]{36}\\.jpg$");

        ArgumentCaptor<BlobParallelUploadOptions> optionsCaptor = ArgumentCaptor.forClass(BlobParallelUploadOptions.class);
        verify(blobClient).uploadWithResponse(optionsCaptor.capture(), isNull(), eq(Context.NONE));
        BlobParallelUploadOptions options = optionsCaptor.getValue();
        assertThat(options.getHeaders().getContentType()).isEqualTo("image/jpeg");
        assertThat(options.getHeaders().getCacheControl()).isEqualTo("public, max-age=2592000");
        assertThat(options.getDataFlux()).isNotNull();
        assertThat(options.getOptionalLength()).isEqualTo((long) jpeg.length);
    }

    @Test
    void storeWrapsRuntimeExceptionInIOException() {
        BlobContainerClient containerClient = mock(BlobContainerClient.class);
        BlobClient blobClient = mock(BlobClient.class);
        when(containerClient.getBlobClient(anyString())).thenReturn(blobClient);
        when(blobClient.uploadWithResponse(any(), isNull(), eq(Context.NONE)))
                .thenThrow(new RuntimeException("Azure unavailable"));

        AzureBlobAvatarStorage storage = new AzureBlobAvatarStorage(containerClient);

        assertThatThrownBy(() -> storage.store(new byte[]{1, 2, 3}))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("Azure Blob Storage");
    }

    @Test
    void deleteByUrlDeletesManagedBlobUrl() {
        BlobContainerClient containerClient = mock(BlobContainerClient.class);
        BlobClient blobClient = mock(BlobClient.class);
        UUID id = UUID.randomUUID();
        String blobName = "v2/" + id + ".jpg";
        when(containerClient.getBlobContainerUrl()).thenReturn(CONTAINER_URL);
        when(containerClient.getBlobClient(blobName)).thenReturn(blobClient);

        AzureBlobAvatarStorage storage = new AzureBlobAvatarStorage(containerClient);
        storage.deleteByUrl(CONTAINER_URL + "/" + blobName);

        verify(blobClient).deleteIfExists();
    }

    @Test
    void deleteByUrlIgnoresForeignOtherContainerAndInvalidUrls() {
        BlobContainerClient containerClient = mock(BlobContainerClient.class);
        when(containerClient.getBlobContainerUrl()).thenReturn(CONTAINER_URL);

        AzureBlobAvatarStorage storage = new AzureBlobAvatarStorage(containerClient);
        UUID id = UUID.randomUUID();

        storage.deleteByUrl(null);
        storage.deleteByUrl("   ");
        storage.deleteByUrl("https://other.blob.core.windows.net/avatars/v2/" + id + ".jpg");
        storage.deleteByUrl("https://stdatlearning01.blob.core.windows.net/other/v2/" + id + ".jpg");
        storage.deleteByUrl(CONTAINER_URL + "/v2/not-a-uuid.jpg");
        storage.deleteByUrl(CONTAINER_URL + "/v1/" + id + ".jpg");
        storage.deleteByUrl("/avatars/v2/" + id + ".jpg");

        verify(containerClient, never()).getBlobClient(anyString());
    }
}
