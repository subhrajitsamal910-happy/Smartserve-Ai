package com.smartserve.service;

import org.springframework.web.multipart.MultipartFile;

public interface SecureFileStorageService {
    String storePrivate(MultipartFile file, String category) throws Exception;
    byte[] readPrivate(String storageReference) throws java.io.IOException;
    void delete(String storageReference);
}
