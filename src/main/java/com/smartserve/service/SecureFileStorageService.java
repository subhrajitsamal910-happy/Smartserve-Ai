package com.smartserve.service;

import org.springframework.web.multipart.MultipartFile;

public interface SecureFileStorageService {
    String storePrivate(MultipartFile file, String category) throws Exception;
    void delete(String storageReference);
}
