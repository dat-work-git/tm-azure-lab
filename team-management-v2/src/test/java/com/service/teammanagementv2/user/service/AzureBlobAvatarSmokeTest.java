package com.service.teammanagementv2.user.service;

import com.azure.storage.blob.BlobContainerClient;
import com.service.teammanagementv2.config.AzureBlobAvatarConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "RUN_AZURE_BLOB_SMOKE", matches = "true")
class AzureBlobAvatarSmokeTest {

    @Test
    void uploadReadPubliclyAndDeleteAvatarBlob() throws Exception {
        String endpoint = System.getenv().getOrDefault(
                "APP_AVATAR_AZURE_ENDPOINT",
                "https://stdatlearning01.blob.core.windows.net"
        );
        String container = System.getenv().getOrDefault("APP_AVATAR_AZURE_CONTAINER", "avatars");

        AzureBlobAvatarConfiguration configuration = new AzureBlobAvatarConfiguration();
        BlobContainerClient containerClient = configuration.avatarBlobContainerClient(endpoint, container);
        AzureBlobAvatarStorage storage = new AzureBlobAvatarStorage(containerClient);

        byte[] jpeg = createMinimalJpeg();
        HttpClient httpClient = HttpClient.newHttpClient();
        String uploadedUrl = null;
        try {
            uploadedUrl = storage.store(jpeg);

            HttpRequest getRequest = HttpRequest.newBuilder(URI.create(uploadedUrl)).GET().build();
            HttpResponse<byte[]> response = httpClient.send(getRequest, HttpResponse.BodyHandlers.ofByteArray());

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                    value -> assertThat(value).contains("image/jpeg")
            );
            assertThat(response.headers().firstValue("Cache-Control")).hasValueSatisfying(
                    value -> assertThat(value).contains("max-age=2592000")
            );
            assertThat(response.body()).isEqualTo(jpeg);
        } finally {
            if (uploadedUrl != null) {
                storage.deleteByUrl(uploadedUrl);
            }
        }

        HttpRequest verifyDeleted = HttpRequest.newBuilder(URI.create(uploadedUrl)).GET().build();
        HttpResponse<byte[]> deletedResponse = httpClient.send(verifyDeleted, HttpResponse.BodyHandlers.ofByteArray());
        assertThat(deletedResponse.statusCode()).isEqualTo(404);
    }

    private byte[] createMinimalJpeg() throws Exception {
        BufferedImage image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.BLUE);
            graphics.fillRect(0, 0, 8, 8);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", output);
        return output.toByteArray();
    }
}
