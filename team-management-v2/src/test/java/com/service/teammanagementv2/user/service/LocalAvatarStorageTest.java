package com.service.teammanagementv2.user.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LocalAvatarStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void storeWritesFileAndReturnsManagedUrl() throws Exception {
        LocalAvatarStorage storage = new LocalAvatarStorage(tempDir.toString());
        byte[] content = new byte[]{1, 2, 3, 4};

        String url = storage.store(content);

        assertThat(url).matches("^/avatars/v2/[0-9a-fA-F-]{36}\\.jpg$");
        String fileName = url.substring("/avatars/v2/".length());
        Path stored = tempDir.resolve("v2").resolve(fileName);
        assertThat(stored).exists();
        assertThat(Files.readAllBytes(stored)).isEqualTo(content);
    }

    @Test
    void deleteByUrlRemovesStoredFile() throws Exception {
        LocalAvatarStorage storage = new LocalAvatarStorage(tempDir.toString());
        String url = storage.store(new byte[]{5, 6, 7});
        String fileName = url.substring("/avatars/v2/".length());
        Path stored = tempDir.resolve("v2").resolve(fileName);
        assertThat(stored).exists();

        storage.deleteByUrl(url);

        assertThat(stored).doesNotExist();
    }

    @Test
    void deleteByUrlIgnoresExternalOrInvalidUrls() throws Exception {
        LocalAvatarStorage storage = new LocalAvatarStorage(tempDir.toString());
        String url = storage.store(new byte[]{8, 9});
        String fileName = url.substring("/avatars/v2/".length());
        Path stored = tempDir.resolve("v2").resolve(fileName);

        storage.deleteByUrl(null);
        storage.deleteByUrl("https://example.com/avatars/v2/" + UUID.randomUUID() + ".jpg");
        storage.deleteByUrl("/avatars/v2/../secret.jpg");
        storage.deleteByUrl("/avatars/v2/not-a-uuid.jpg");

        assertThat(stored).exists();
    }
}
