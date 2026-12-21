package com.service.teammanagementv2.config;

import com.azure.identity.DefaultAzureCredentialBuilder;
import com.azure.storage.blob.BlobContainerClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "app.avatar.storage-type", havingValue = "azure-blob")
public class AzureBlobAvatarConfiguration {

    @Bean
    public BlobContainerClient avatarBlobContainerClient(
            @Value("${app.avatar.azure.endpoint:}") String endpoint,
            @Value("${app.avatar.azure.container:avatars}") String containerName
    ) {
        if (endpoint == null || endpoint.isBlank()) {
            throw new IllegalStateException("app.avatar.azure.endpoint must be configured when app.avatar.storage-type=azure-blob");
        }
        if (containerName == null || containerName.isBlank()) {
            throw new IllegalStateException("app.avatar.azure.container must be configured when app.avatar.storage-type=azure-blob");
        }
        BlobServiceClient serviceClient = new BlobServiceClientBuilder()
                .endpoint(endpoint.trim())
                .credential(new DefaultAzureCredentialBuilder().build())
                .buildClient();
        return serviceClient.getBlobContainerClient(containerName.trim());
    }
}
