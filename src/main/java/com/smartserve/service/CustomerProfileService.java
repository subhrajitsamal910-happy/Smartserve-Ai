package com.smartserve.service;

import org.springframework.web.multipart.MultipartFile;

import com.smartserve.dto.request.CustomerProfileUpdateRequest;
import com.smartserve.dto.response.CustomerProfileResponse;
import com.smartserve.dto.response.ProfilePhotoContent;

public interface CustomerProfileService {
    CustomerProfileResponse getMyProfile(Long userId);
    CustomerProfileResponse updateMyProfile(Long userId, CustomerProfileUpdateRequest request);
    CustomerProfileResponse updateMyPhoto(Long userId, MultipartFile photo);
    void deleteMyPhoto(Long userId);
    ProfilePhotoContent getMyPhoto(Long userId);
}
