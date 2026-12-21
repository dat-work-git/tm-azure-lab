package com.service.teammanagementv2.user.service;

import java.io.IOException;

public interface AvatarStorage {

    String store(byte[] jpegContents) throws IOException;

    void deleteByUrl(String avatarUrl);
}
