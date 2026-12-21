package com.smartserve.service;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import com.smartserve.dto.request.ProviderProfileUpdateRequest;
import com.smartserve.dto.response.AdminProviderDocumentResponse;
import com.smartserve.dto.response.PrivateFileContent;
import com.smartserve.dto.response.ProviderAccountResponse;
import com.smartserve.dto.response.ProviderApprovalStatusResponse;
import com.smartserve.dto.response.ProviderDocumentResponse;
import com.smartserve.dto.response.ProviderProfileCompletionResponse;
import com.smartserve.dto.response.ProviderProfileResponse;
import com.smartserve.dto.response.ProviderVerificationStatusResponse;
import com.smartserve.entity.ProviderDocumentType;

public interface ProviderProfileService {
    ProviderProfileResponse getMyProfile(Long userId);
    ProviderProfileResponse updateMyProfile(Long userId, ProviderProfileUpdateRequest request);
    ProviderProfileResponse updateMyPhoto(Long userId, MultipartFile photo);
    void deleteMyPhoto(Long userId);
    PrivateFileContent getMyPhoto(Long userId);
    ProviderDocumentResponse uploadDocument(Long userId, ProviderDocumentType type, MultipartFile file);
    List<ProviderDocumentResponse> listDocuments(Long userId);
    PrivateFileContent getDocument(Long userId, Long documentId);
    void deleteDocument(Long userId, Long documentId);
    ProviderVerificationStatusResponse getVerificationStatus(Long userId);
    ProviderApprovalStatusResponse getApprovalStatus(Long userId);
    ProviderProfileCompletionResponse getCompletion(Long userId);
    ProviderAccountResponse getAccount(Long userId);
    List<AdminProviderDocumentResponse> listPendingDocuments();
    AdminProviderDocumentResponse getAdminDocument(Long documentId);
    List<AdminProviderDocumentResponse> listAdminDocuments(Long providerProfileId);
    AdminProviderDocumentResponse getAdminDocument(Long providerProfileId, Long documentId);
    PrivateFileContent getAdminDocumentFile(Long documentId);
    PrivateFileContent getAdminProviderPhoto(Long providerProfileId);
    AdminProviderDocumentResponse approveDocument(Long adminUserId, Long documentId);
    AdminProviderDocumentResponse rejectDocument(Long adminUserId, Long documentId, String reason);
}
