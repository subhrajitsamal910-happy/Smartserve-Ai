package com.smartserve.service;

import org.springframework.web.multipart.MultipartFile;

import com.smartserve.dto.request.ProviderRegisterRequest;
import com.smartserve.dto.response.ProviderRegisterResponse;

public interface ProviderRegistrationService {
    ProviderRegisterResponse register(ProviderRegisterRequest request,
            MultipartFile profilePhoto,
            MultipartFile governmentIdDocument,
            MultipartFile businessRegistrationDocument);
}
