package com.smartserve.serviceimpl;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
import com.smartserve.entity.IdentityVerificationRecord;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderDocument;
import com.smartserve.entity.ProviderDocumentStatus;
import com.smartserve.entity.ProviderDocumentType;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.ProviderService;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.exception.InvalidDocumentException;
import com.smartserve.exception.ProviderDocumentNotFoundException;
import com.smartserve.exception.ProviderFileTooLargeException;
import com.smartserve.exception.ProviderProfileConflictException;
import com.smartserve.exception.ProviderProfileNotFoundException;
import com.smartserve.exception.UnsupportedProviderFileException;
import com.smartserve.repository.IdentityVerificationRecordRepository;
import com.smartserve.repository.ProviderDocumentRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.ProviderServiceRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.ProviderProfileService;
import com.smartserve.service.SecureFileStorageService;

@Service
public class ProviderProfileServiceImpl implements ProviderProfileService {
    private static final Set<String> PHOTO_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png");
    private static final Set<String> DOCUMENT_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".pdf");
    private final ProviderProfileRepository profileRepository;
    private final ProviderDocumentRepository documentRepository;
    private final ProviderServiceRepository providerServiceRepository;
    private final IdentityVerificationRecordRepository identityRepository;
    private final UserRepository userRepository;
    private final SecureFileStorageService storageService;
    private final long maxPhotoBytes;
    private final long maxDocumentBytes;

    public ProviderProfileServiceImpl(ProviderProfileRepository profileRepository,
            ProviderDocumentRepository documentRepository, ProviderServiceRepository providerServiceRepository,
            IdentityVerificationRecordRepository identityRepository, UserRepository userRepository,
            SecureFileStorageService storageService,
            @Value("${smartserve.storage.max-profile-size:5242880}") long maxPhotoBytes,
            @Value("${smartserve.storage.max-document-size:10485760}") long maxDocumentBytes) {
        this.profileRepository = profileRepository;
        this.documentRepository = documentRepository;
        this.providerServiceRepository = providerServiceRepository;
        this.identityRepository = identityRepository;
        this.userRepository = userRepository;
        this.storageService = storageService;
        this.maxPhotoBytes = maxPhotoBytes;
        this.maxDocumentBytes = maxDocumentBytes;
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderProfileResponse getMyProfile(Long userId) {
        ProviderProfile profile = findProfile(userId);
        return toProfileResponse(profile, providerServiceRepository.findAllByProviderProfileId(profile.getId()),
                documentRepository.findAllByProviderProfileIdOrderByUploadedAtDesc(profile.getId()));
    }

    @Override
    @Transactional
    public ProviderProfileResponse updateMyProfile(Long userId, ProviderProfileUpdateRequest request) {
        ProviderProfile profile = findProfile(userId);
        User user = profile.getUser();
        String firstName = request.getFirstName().trim();
        String lastName = request.getLastName().trim();
        if (firstName.length() + lastName.length() + 1 > 100) {
            throw new IllegalArgumentException("Combined first and last name must not exceed 100 characters.");
        }
        profile.setFirstName(firstName);
        profile.setLastName(lastName);
        profile.setGender(request.getGender());
        profile.setDateOfBirth(request.getDateOfBirth());
        if (request.getProfessionalBio() != null) {
            profile.setBusinessDescription(request.getProfessionalBio().trim());
        }
        profile.setYearsOfExperience(request.getExperienceYears());
        if (request.getQualification() != null) {
            profile.setQualification(request.getQualification().trim());
        }
        profile.setState(request.getState().trim());
        profile.setCity(request.getCity().trim());
        profile.setStreetArea(request.getArea().trim());
        profile.setPinCode(request.getPostalCode().trim());
        user.setFullName(firstName + " " + lastName);
        user.setPhoneNumber(request.getPhoneNumber().trim());

        List<ProviderService> services = providerServiceRepository.findAllByProviderProfileId(profile.getId());
        String skills = String.join(", ", request.getSkills().stream().map(String::trim).toList());
        if (services.isEmpty()) throw new ProviderProfileNotFoundException();
        services.get(0).setSpecificServicesOffered(skills);
        profile = profileRepository.saveAndFlush(profile);
        return toProfileResponse(profile, services,
                documentRepository.findAllByProviderProfileIdOrderByUploadedAtDesc(profile.getId()));
    }

    @Override
    @Transactional
    public ProviderProfileResponse updateMyPhoto(Long userId, MultipartFile photo) {
        ProviderProfile profile = findProfile(userId);
        validatePhoto(photo);
        ProviderDocument existing = documentRepository
                .findTopByProviderProfileIdAndDocumentTypeOrderByIdDesc(profile.getId(), ProviderDocumentType.PROFILE_PHOTO)
                .filter(document -> document.getArchivedAt() == null).orElse(null);
        String oldReference = existing == null ? null : existing.getStorageReference();
        String newReference = store(photo, "provider-profile-photos");
        registerFileCleanup(newReference, oldReference);
        if (existing == null) {
            existing = new ProviderDocument();
            existing.setProviderProfile(profile);
            existing.setDocumentType(ProviderDocumentType.PROFILE_PHOTO);
            existing.setVerificationStatus(ProviderDocumentStatus.APPROVED);
        }
        existing.setStorageReference(newReference);
        existing.setOriginalFileName(safeFilename(photo.getOriginalFilename()));
        existing.setContentType(contentType(newReference));
        existing.setFileSize(photo.getSize());
        existing.setUploadedAt(LocalDateTime.now(ZoneOffset.UTC));
        documentRepository.saveAndFlush(existing);
        return toProfileResponse(profile, providerServiceRepository.findAllByProviderProfileId(profile.getId()),
                documentRepository.findAllByProviderProfileIdOrderByUploadedAtDesc(profile.getId()));
    }

    @Override
    public void deleteMyPhoto(Long userId) {
        findProfile(userId);
        throw new ProviderProfileConflictException("A provider profile photo is mandatory and cannot be deleted without replacement.");
    }

    @Override
    @Transactional(readOnly = true)
    public PrivateFileContent getMyPhoto(Long userId) {
        ProviderProfile profile = findProfile(userId);
        ProviderDocument photo = documentRepository
                .findTopByProviderProfileIdAndDocumentTypeOrderByIdDesc(profile.getId(), ProviderDocumentType.PROFILE_PHOTO)
                .filter(document -> document.getArchivedAt() == null).orElseThrow(ProviderDocumentNotFoundException::new);
        return readFile(photo);
    }

    @Override
    @Transactional
    public ProviderDocumentResponse uploadDocument(Long userId, ProviderDocumentType type, MultipartFile file) {
        ProviderProfile profile = findProfile(userId);
        validateDocument(file, type);
        ProviderDocument document = new ProviderDocument();
        document.setProviderProfile(profile);
        document.setDocumentType(type);
        document.setVerificationStatus(ProviderDocumentStatus.PENDING);
        documentRepository.findTopByProviderProfileIdAndDocumentTypeAndVerificationStatusOrderByIdDesc(
                profile.getId(), type, ProviderDocumentStatus.REJECTED).ifPresent(document::setReplacesDocument);
        document.setStorageReference(store(file, "provider-verification-documents"));
        registerFileCleanup(document.getStorageReference(), null);
        document.setOriginalFileName(safeFilename(file.getOriginalFilename()));
        document.setContentType(contentType(document.getStorageReference()));
        document.setFileSize(file.getSize());
        document.setUploadedAt(LocalDateTime.now(ZoneOffset.UTC));
        documentRepository.saveAndFlush(document);
        if (isIdentityDocument(type)) {
            profile.setIdentityVerificationStatus(IdentityVerificationStatus.PENDING);
            profile.setVerificationSubmittedAt(document.getUploadedAt());
            profile.setVerificationDecisionAt(null);
            profile.setVerificationRejectionReason(null);
        }
        return toDocumentResponse(document);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProviderDocumentResponse> listDocuments(Long userId) {
        ProviderProfile profile = findProfile(userId);
        return documentRepository.findAllByProviderProfileIdOrderByUploadedAtDesc(profile.getId()).stream()
                .filter(document -> document.getArchivedAt() == null && document.getDocumentType() != ProviderDocumentType.PROFILE_PHOTO)
                .map(this::toDocumentResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PrivateFileContent getDocument(Long userId, Long documentId) {
        ProviderDocument document = ownedDocument(userId, documentId);
        return readFile(document);
    }

    @Override
    @Transactional
    public void deleteDocument(Long userId, Long documentId) {
        ProviderDocument document = ownedDocument(userId, documentId);
        if (document.getVerificationStatus() == ProviderDocumentStatus.APPROVED) {
            throw new ProviderProfileConflictException("Approved documents cannot be deleted; submit a new version for review.");
        }
        String oldReference = document.getStorageReference();
        registerFileCleanup(null, oldReference);
        document.setArchivedAt(LocalDateTime.now(ZoneOffset.UTC));
        documentRepository.save(document);
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderVerificationStatusResponse getVerificationStatus(Long userId) {
        ProviderProfile profile = findProfile(userId);
        List<ProviderDocumentResponse> documents = documentRepository
                .findAllByProviderProfileIdOrderByUploadedAtDesc(profile.getId()).stream()
                .filter(document -> document.getArchivedAt() == null && document.getDocumentType() != ProviderDocumentType.PROFILE_PHOTO)
                .map(this::toDocumentResponse).toList();
        List<ProviderDocumentResponse> pending = documents.stream()
                .filter(document -> document.verificationStatus() == ProviderDocumentStatus.PENDING).toList();
        List<ProviderDocumentResponse> approved = documents.stream()
                .filter(document -> document.verificationStatus() == ProviderDocumentStatus.APPROVED).toList();
        List<ProviderDocumentResponse> rejected = documents.stream()
                .filter(document -> document.verificationStatus() == ProviderDocumentStatus.REJECTED).toList();
        LocalDateTime latestReview = documents.stream().map(ProviderDocumentResponse::reviewedAt)
                .filter(java.util.Objects::nonNull).max(LocalDateTime::compareTo).orElse(profile.getVerificationDecisionAt());
        IdentityVerificationRecord identity = identityRecord(profile);
        String identityRejectionReason = identity != null && identity.getRejectionReason() != null
                ? identity.getRejectionReason() : profile.getVerificationRejectionReason();
        return new ProviderVerificationStatusResponse(profile.getIdentityVerificationStatus(), documents,
                pending, approved, rejected, profile.getVerificationSubmittedAt(), latestReview, identityRejectionReason);
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderApprovalStatusResponse getApprovalStatus(Long userId) {
        ProviderProfile profile = findProfile(userId);
        return new ProviderApprovalStatusResponse(profile.getApprovalStatus(), profile.getApprovalDate(),
                profile.getApprovalRejectionReason(), profile.getBusinessName(), profile.getUser().getEmail());
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderProfileCompletionResponse getCompletion(Long userId) {
        ProviderProfile profile = findProfile(userId);
        List<ProviderService> services = providerServiceRepository.findAllByProviderProfileId(profile.getId());
        List<ProviderDocument> docs = documentRepository.findAllByProviderProfileIdOrderByUploadedAtDesc(profile.getId())
                .stream().filter(doc -> doc.getArchivedAt() == null).toList();
        List<String> missing = new ArrayList<>();
        User user = profile.getUser();
        String[] names = splitName(profile, user);
        addIfMissing(missing, "First name", hasText(names[0]));
        addIfMissing(missing, "Last name", hasText(names[1]));
        addIfMissing(missing, "Phone number", hasText(user.getPhoneNumber()));
        addIfMissing(missing, "Gender", profile.getGender() != null);
        addIfMissing(missing, "Date of birth", profile.getDateOfBirth() != null);
        addIfMissing(missing, "Profile photo", docs.stream().anyMatch(doc -> doc.getDocumentType() == ProviderDocumentType.PROFILE_PHOTO));
        addIfMissing(missing, "Professional bio", hasText(profile.getBusinessDescription()));
        addIfMissing(missing, "Experience", profile.getYearsOfExperience() != null);
        addIfMissing(missing, "Qualification", hasText(profile.getQualification()));
        addIfMissing(missing, "Skills", services.stream().anyMatch(service -> hasText(service.getSpecificServicesOffered())));
        addIfMissing(missing, "State", hasText(profile.getState()));
        addIfMissing(missing, "City", hasText(profile.getCity()));
        addIfMissing(missing, "Area", hasText(profile.getStreetArea()));
        addIfMissing(missing, "Postal code", hasText(profile.getPinCode()));
        addIfMissing(missing, "Identity verification", profile.getIdentityVerificationStatus() == com.smartserve.entity.IdentityVerificationStatus.VERIFIED);
        boolean verifiedIdentityDocument = docs.stream().anyMatch(doc ->
                (doc.getDocumentType() == ProviderDocumentType.GOVERNMENT_ID
                        || doc.getDocumentType() == ProviderDocumentType.IDENTITY_PROOF
                        || doc.getDocumentType() == ProviderDocumentType.AADHAAR_SUPPORTING_DOCUMENT)
                        && effectiveStatus(doc) == ProviderDocumentStatus.APPROVED);
        addIfMissing(missing, "Approved identity document", verifiedIdentityDocument);
        int total = 16;
        int completed = total - missing.size();
        return new ProviderProfileCompletionResponse((completed * 100) / total, completed, total, missing);
    }

    @Override
    @Transactional(readOnly = true)
    public ProviderAccountResponse getAccount(Long userId) {
        ProviderProfile profile = findProfile(userId);
        User user = profile.getUser();
        return new ProviderAccountResponse(profile.getId(), user.getEmail(),
                Boolean.TRUE.equals(user.getIsActive()) ? "ACTIVE" : "INACTIVE", user.getCreatedAt(),
                user.getUpdatedAt(), profile.getApprovalStatus(), profile.getIdentityVerificationStatus());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminProviderDocumentResponse> listPendingDocuments() {
        return documentRepository.findPendingForReview().stream().map(this::toAdminDocumentResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminProviderDocumentResponse getAdminDocument(Long documentId) {
        return toAdminDocumentResponse(adminDocument(documentId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminProviderDocumentResponse> listAdminDocuments(Long providerProfileId) {
        findProfileById(providerProfileId);
        return documentRepository.findAllByProviderProfileIdAndArchivedAtIsNullOrderByUploadedAtDesc(providerProfileId)
                .stream().filter(document -> document.getDocumentType() != ProviderDocumentType.PROFILE_PHOTO)
                .map(this::toAdminDocumentResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminProviderDocumentResponse getAdminDocument(Long providerProfileId, Long documentId) {
        findProfileById(providerProfileId);
        ProviderDocument document = documentRepository.findByIdAndProviderProfileIdAndArchivedAtIsNull(documentId, providerProfileId)
                .filter(value -> value.getDocumentType() != ProviderDocumentType.PROFILE_PHOTO)
                .orElseThrow(ProviderDocumentNotFoundException::new);
        return toAdminDocumentResponse(document);
    }

    @Override
    @Transactional(readOnly = true)
    public PrivateFileContent getAdminDocumentFile(Long documentId) {
        return readFile(adminDocument(documentId));
    }

    @Override
    @Transactional(readOnly = true)
    public PrivateFileContent getAdminProviderPhoto(Long providerProfileId) {
        findProfileById(providerProfileId);
        ProviderDocument photo = documentRepository
                .findTopByProviderProfileIdAndDocumentTypeAndArchivedAtIsNullOrderByIdDesc(
                        providerProfileId, ProviderDocumentType.PROFILE_PHOTO)
                .orElseThrow(ProviderDocumentNotFoundException::new);
        return readFile(photo);
    }

    @Override
    @Transactional
    public AdminProviderDocumentResponse approveDocument(Long adminUserId, Long documentId) {
        return reviewDocument(adminUserId, documentId, ProviderDocumentStatus.APPROVED, null);
    }

    @Override
    @Transactional
    public AdminProviderDocumentResponse rejectDocument(Long adminUserId, Long documentId, String reason) {
        if (!hasText(reason) || reason.trim().length() < 10 || reason.trim().length() > 500) {
            throw new IllegalArgumentException("Rejection reason must be between 10 and 500 characters.");
        }
        return reviewDocument(adminUserId, documentId, ProviderDocumentStatus.REJECTED, reason.trim());
    }

    private AdminProviderDocumentResponse reviewDocument(Long adminUserId, Long documentId,
            ProviderDocumentStatus decision, String rejectionReason) {
        User reviewer = userRepository.findById(adminUserId)
                .filter(user -> Boolean.TRUE.equals(user.getIsActive())
                        && user.getRole() != null && user.getRole().getName() == RoleName.ADMIN)
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Admin access required."));
        ProviderDocument document = documentRepository.findByIdForReview(documentId)
                .filter(value -> value.getDocumentType() != ProviderDocumentType.PROFILE_PHOTO
                        && value.getArchivedAt() == null)
                .orElseThrow(ProviderDocumentNotFoundException::new);
        if (effectiveStatus(document) != ProviderDocumentStatus.PENDING) {
            throw new ProviderProfileConflictException("Only pending documents can be reviewed; this document already has a decision.");
        }
        LocalDateTime reviewedAt = LocalDateTime.now(ZoneOffset.UTC);
        document.setVerificationStatus(decision);
        document.setReviewedBy(reviewer);
        document.setReviewedAt(reviewedAt);
        document.setRejectionReason(rejectionReason);
        documentRepository.saveAndFlush(document);
        if (isIdentityDocument(document.getDocumentType())) {
            updateIdentityStatus(document.getProviderProfile(), reviewedAt);
        }
        return toAdminDocumentResponse(document);
    }

    private void updateIdentityStatus(ProviderProfile profile, LocalDateTime reviewedAt) {
        List<ProviderDocument> documents = documentRepository
                .findAllByProviderProfileIdOrderByUploadedAtDesc(profile.getId()).stream()
                .filter(document -> document.getArchivedAt() == null && isIdentityDocument(document.getDocumentType()))
                .toList();
        boolean pending = documents.stream().anyMatch(document -> effectiveStatus(document) == ProviderDocumentStatus.PENDING);
        boolean approved = documents.stream().anyMatch(document -> effectiveStatus(document) == ProviderDocumentStatus.APPROVED);
        profile.setIdentityVerificationStatus(pending ? IdentityVerificationStatus.PENDING
                : approved ? IdentityVerificationStatus.VERIFIED : IdentityVerificationStatus.FAILED);
        profile.setVerificationDecisionAt(reviewedAt);
        profile.setVerificationRejectionReason(approved ? null : documents.stream()
                .filter(document -> effectiveStatus(document) == ProviderDocumentStatus.REJECTED)
                .map(ProviderDocument::getRejectionReason).filter(this::hasText).findFirst().orElse(null));
    }

    private ProviderDocument adminDocument(Long documentId) {
        return documentRepository.findById(documentId)
                .filter(document -> document.getDocumentType() != ProviderDocumentType.PROFILE_PHOTO
                        && document.getArchivedAt() == null)
                .orElseThrow(ProviderDocumentNotFoundException::new);
    }

    private AdminProviderDocumentResponse toAdminDocumentResponse(ProviderDocument document) {
        ProviderProfile profile = document.getProviderProfile();
        User provider = profile.getUser();
        return new AdminProviderDocumentResponse(document.getId(), provider.getId(), provider.getEmail(),
                profile.getBusinessName(), document.getDocumentType(), safeFilename(document.getOriginalFileName()),
                document.getContentType(), document.getFileSize(), document.getUploadedAt(), effectiveStatus(document),
                document.getReviewedAt(), document.getReviewedBy() == null ? null : document.getReviewedBy().getEmail(),
                document.getRejectionReason(), document.getReplacesDocument() == null ? null : document.getReplacesDocument().getId());
    }

    private boolean isIdentityDocument(ProviderDocumentType type) {
        return type == ProviderDocumentType.GOVERNMENT_ID || type == ProviderDocumentType.IDENTITY_PROOF
                || type == ProviderDocumentType.AADHAAR_SUPPORTING_DOCUMENT;
    }

    private ProviderProfile findProfile(Long userId) {
        return profileRepository.findByUserId(userId).orElseThrow(ProviderProfileNotFoundException::new);
    }

    private ProviderProfile findProfileById(Long profileId) {
        return profileRepository.findById(profileId).orElseThrow(ProviderProfileNotFoundException::new);
    }

    private ProviderDocument ownedDocument(Long userId, Long documentId) {
        return documentRepository.findByIdAndProviderProfileUserId(documentId, userId)
                .filter(document -> document.getArchivedAt() == null && document.getDocumentType() != ProviderDocumentType.PROFILE_PHOTO)
                .orElseThrow(ProviderDocumentNotFoundException::new);
    }

    private PrivateFileContent readFile(ProviderDocument document) {
        try {
            return new PrivateFileContent(storageService.readPrivate(document.getStorageReference()),
                    contentType(document.getStorageReference()), safeFilename(document.getOriginalFileName()));
        } catch (IOException exception) {
            throw new ProviderDocumentNotFoundException();
        }
    }

    private String store(MultipartFile file, String category) {
        try {
            return storageService.storePrivate(file, category);
        } catch (InvalidDocumentException exception) {
            throw new UnsupportedProviderFileException(exception.getMessage());
        } catch (Exception exception) {
            throw new IllegalStateException("Provider file could not be stored.", exception);
        }
    }

    private void validatePhoto(MultipartFile photo) {
        if (photo == null || photo.isEmpty()) throw new InvalidDocumentException("A provider profile photo is required.");
        if (photo.getSize() > maxPhotoBytes) throw new ProviderFileTooLargeException(maxPhotoBytes);
        String extension = extensionOf(photo.getOriginalFilename());
        if (!PHOTO_EXTENSIONS.contains(extension)) throw new UnsupportedProviderFileException("Only JPEG and PNG profile photos are supported.");
        validateContentType(photo, extension);
        try (InputStream input = photo.getInputStream();
                javax.imageio.stream.ImageInputStream image = javax.imageio.ImageIO.createImageInputStream(input)) {
            if (image == null) throw new UnsupportedProviderFileException("Provider profile photo is not a valid image.");
            var readers = javax.imageio.ImageIO.getImageReaders(image);
            if (!readers.hasNext()) throw new UnsupportedProviderFileException("Provider profile photo is not a valid image.");
            var reader = readers.next();
            try {
                reader.setInput(image, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                boolean formatMatches = extension.equals(".png") ? format.equals("png") : format.equals("jpeg") || format.equals("jpg");
                if (!formatMatches || pixels <= 0 || pixels > 25_000_000L) {
                    throw new UnsupportedProviderFileException("Provider profile photo format or dimensions are not supported.");
                }
            } finally { reader.dispose(); }
        } catch (IOException exception) {
            throw new InvalidDocumentException("Provider profile photo could not be read.");
        }
    }

    private void validateDocument(MultipartFile file, ProviderDocumentType type) {
        if (file == null || file.isEmpty()) throw new InvalidDocumentException("A verification document is required.");
        if (type == null || type == ProviderDocumentType.PROFILE_PHOTO) {
            throw new IllegalArgumentException("A supported verification document type is required.");
        }
        if (file.getSize() > maxDocumentBytes) throw new ProviderFileTooLargeException(maxDocumentBytes);
        String extension = extensionOf(file.getOriginalFilename());
        if (!DOCUMENT_EXTENSIONS.contains(extension)) throw new UnsupportedProviderFileException("Only PDF, JPEG and PNG documents are supported.");
        if (extension.equals(".pdf")) {
            try {
                byte[] prefix = file.getBytes();
                if (prefix.length < 4 || prefix[0] != 0x25 || prefix[1] != 0x50 || prefix[2] != 0x44 || prefix[3] != 0x46) {
                    throw new UnsupportedProviderFileException("Uploaded file is not a valid PDF.");
                }
            } catch (IOException exception) {
                throw new InvalidDocumentException("Provider document could not be read.");
            }
        } else {
            validatePhotoContentOnly(file, extension);
        }
        validateContentType(file, extension);
    }

    private void validatePhotoContentOnly(MultipartFile file, String extension) {
        try (InputStream input = file.getInputStream();
                javax.imageio.stream.ImageInputStream image = javax.imageio.ImageIO.createImageInputStream(input)) {
            if (image == null || !javax.imageio.ImageIO.getImageReaders(image).hasNext()) {
                throw new UnsupportedProviderFileException("Uploaded document is not a valid image.");
            }
        } catch (IOException exception) {
            throw new InvalidDocumentException("Provider document could not be read.");
        }
    }

    private void validateContentType(MultipartFile file, String extension) {
        String mime = file.getContentType();
        boolean valid = mime == null || (extension.equals(".pdf") ? mime.equalsIgnoreCase("application/pdf")
                : extension.equals(".png") ? mime.equalsIgnoreCase("image/png")
                : mime.equalsIgnoreCase("image/jpeg") || mime.equalsIgnoreCase("image/jpg"));
        if (!valid) throw new UnsupportedProviderFileException("Declared content type does not match the supported file extension.");
    }

    private String toPhotoUrl(ProviderProfile profile, List<ProviderDocument> docs) {
        return docs.stream().anyMatch(document -> document.getDocumentType() == ProviderDocumentType.PROFILE_PHOTO
                && document.getArchivedAt() == null) ? "/api/provider/profile/photo" : null;
    }

    private ProviderProfileResponse toProfileResponse(ProviderProfile profile, List<ProviderService> services,
            List<ProviderDocument> docs) {
        User user = profile.getUser();
        String[] name = splitName(profile, user);
        ProviderProfileCompletionResponse completion = calculateCompletion(profile, services, docs, name);
        List<String> skills = services.stream().flatMap(service -> java.util.Arrays.stream(
                service.getSpecificServicesOffered() == null ? new String[0]
                        : service.getSpecificServicesOffered().split("[,;\\n]")))
                .map(String::trim).filter(value -> !value.isBlank()).distinct().toList();
        return new ProviderProfileResponse(profile.getId(), name[0], name[1], user.getEmail(), user.getPhoneNumber(),
                profile.getGender(), profile.getDateOfBirth(), toPhotoUrl(profile, docs),
                profile.getBusinessDescription(), profile.getYearsOfExperience(), skills, profile.getQualification(),
                profile.getState(), profile.getCity(), profile.getStreetArea(), profile.getPinCode(),
                Boolean.TRUE.equals(user.getIsActive()) ? "ACTIVE" : "INACTIVE", profile.getApprovalStatus(),
                profile.getIdentityVerificationStatus(), completion.completionPercentage(), user.getCreatedAt(), profile.getUpdatedAt());
    }

    private ProviderProfileCompletionResponse calculateCompletion(ProviderProfile profile, List<ProviderService> services,
            List<ProviderDocument> docs, String[] names) {
        List<String> missing = new ArrayList<>();
        User user = profile.getUser();
        addIfMissing(missing, "First name", hasText(names[0]));
        addIfMissing(missing, "Last name", hasText(names[1]));
        addIfMissing(missing, "Phone number", hasText(user.getPhoneNumber()));
        addIfMissing(missing, "Gender", profile.getGender() != null);
        addIfMissing(missing, "Date of birth", profile.getDateOfBirth() != null);
        addIfMissing(missing, "Profile photo", docs.stream().anyMatch(doc -> doc.getDocumentType() == ProviderDocumentType.PROFILE_PHOTO && doc.getArchivedAt() == null));
        addIfMissing(missing, "Professional bio", hasText(profile.getBusinessDescription()));
        addIfMissing(missing, "Experience", profile.getYearsOfExperience() != null);
        addIfMissing(missing, "Qualification", hasText(profile.getQualification()));
        addIfMissing(missing, "Skills", services.stream().anyMatch(service -> hasText(service.getSpecificServicesOffered())));
        addIfMissing(missing, "State", hasText(profile.getState()));
        addIfMissing(missing, "City", hasText(profile.getCity()));
        addIfMissing(missing, "Area", hasText(profile.getStreetArea()));
        addIfMissing(missing, "Postal code", hasText(profile.getPinCode()));
        addIfMissing(missing, "Identity verification", profile.getIdentityVerificationStatus() == com.smartserve.entity.IdentityVerificationStatus.VERIFIED);
        boolean verifiedIdentity = docs.stream().anyMatch(doc -> doc.getArchivedAt() == null
                && (doc.getDocumentType() == ProviderDocumentType.GOVERNMENT_ID || doc.getDocumentType() == ProviderDocumentType.IDENTITY_PROOF)
                && effectiveStatus(doc) == ProviderDocumentStatus.APPROVED);
        addIfMissing(missing, "Approved identity document", verifiedIdentity);
        return new ProviderProfileCompletionResponse(((16 - missing.size()) * 100) / 16,
                16 - missing.size(), 16, missing);
    }

    private IdentityVerificationRecord identityRecord(ProviderProfile profile) {
        if (profile.getIdentityVerificationReference() == null) return null;
        return identityRepository.findByVerificationReferenceAndEmail(profile.getIdentityVerificationReference(),
                profile.getUser().getEmail()).orElse(null);
    }

    private ProviderDocumentResponse toDocumentResponse(ProviderDocument document) {
        return new ProviderDocumentResponse(document.getId(), document.getDocumentType(),
                safeFilename(document.getOriginalFileName()), document.getContentType(), document.getFileSize(),
                document.getUploadedAt(), effectiveStatus(document), document.getReviewedAt(), document.getRejectionReason());
    }

    private ProviderDocumentStatus effectiveStatus(ProviderDocument document) {
        return document.getVerificationStatus() == null ? ProviderDocumentStatus.PENDING : document.getVerificationStatus();
    }

    private String[] splitName(ProviderProfile profile, User user) {
        if (profile.getFirstName() != null && profile.getLastName() != null) return new String[] {profile.getFirstName(), profile.getLastName()};
        String[] parts = user.getFullName().trim().split("\\s+", 2);
        return new String[] {profile.getFirstName() == null ? parts[0] : profile.getFirstName(),
                profile.getLastName() == null ? (parts.length > 1 ? parts[1] : "") : profile.getLastName()};
    }

    private void addIfMissing(List<String> missing, String name, boolean complete) { if (!complete) missing.add(name); }
    private boolean hasText(String value) { return value != null && !value.isBlank(); }
    private String extensionOf(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot).toLowerCase(Locale.ROOT);
    }
    private String contentType(String ref) {
        return switch (extensionOf(ref)) {
            case ".png" -> "image/png";
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".pdf" -> "application/pdf";
            default -> "application/octet-stream";
        };
    }
    private String safeFilename(String name) {
        if (name == null || name.isBlank()) return "document";
        String safe = name.replace('\\', '/');
        safe = safe.substring(safe.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "_");
        return safe.length() > 100 ? safe.substring(safe.length() - 100) : safe;
    }
    private void registerFileCleanup(String newRef, String oldRef) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) throw new IllegalStateException("File changes require a transaction.");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                if (oldRef != null && !oldRef.equals(newRef)) storageService.delete(oldRef);
            }
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED && newRef != null) storageService.delete(newRef);
            }
        });
    }
}
