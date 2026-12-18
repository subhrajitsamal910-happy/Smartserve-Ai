package com.smartserve.serviceimpl;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.smartserve.dto.request.CustomerProfileUpdateRequest;
import com.smartserve.dto.response.CustomerProfileResponse;
import com.smartserve.dto.response.ProfilePhotoContent;
import com.smartserve.entity.CustomerProfile;
import com.smartserve.entity.User;
import com.smartserve.exception.CustomerProfileNotFoundException;
import com.smartserve.exception.InvalidDocumentException;
import com.smartserve.exception.ProfilePhotoNotFoundException;
import com.smartserve.exception.ProfilePhotoTooLargeException;
import com.smartserve.exception.UnsupportedProfilePhotoException;
import com.smartserve.repository.CustomerProfileRepository;
import com.smartserve.service.CustomerProfileService;
import com.smartserve.service.SecureFileStorageService;

@Service
public class CustomerProfileServiceImpl implements CustomerProfileService {
    private static final Set<String> PHOTO_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png");
    private final CustomerProfileRepository profileRepository;
    private final SecureFileStorageService storageService;
    private final long maxPhotoBytes;

    public CustomerProfileServiceImpl(CustomerProfileRepository profileRepository,
            SecureFileStorageService storageService,
            @Value("${smartserve.storage.max-profile-size:5242880}") long maxPhotoBytes) {
        this.profileRepository = profileRepository;
        this.storageService = storageService;
        this.maxPhotoBytes = maxPhotoBytes;
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerProfileResponse getMyProfile(Long userId) {
        return toResponse(findProfile(userId));
    }

    @Override
    @Transactional
    public CustomerProfileResponse updateMyProfile(Long userId, CustomerProfileUpdateRequest request) {
        CustomerProfile profile = findProfile(userId);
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
        user.setFullName(profile.getFirstName() + " " + profile.getLastName());
        user.setPhoneNumber(request.getPhoneNumber().trim());
        return toResponse(profileRepository.saveAndFlush(profile));
    }

    @Override
    @Transactional
    public CustomerProfileResponse updateMyPhoto(Long userId, MultipartFile photo) {
        CustomerProfile profile = findProfile(userId);
        validatePhoto(photo);
        String oldReference = profile.getProfilePhotoReference();
        final String newReference;
        try {
            newReference = storageService.storePrivate(photo, "customer-profile-photos");
        } catch (InvalidDocumentException exception) {
            throw new UnsupportedProfilePhotoException(exception.getMessage());
        } catch (Exception exception) {
            throw new IllegalStateException("Profile photo could not be stored.", exception);
        }

        profile.setProfilePhotoReference(newReference);
        registerPhotoCleanup(newReference, oldReference);
        return toResponse(profileRepository.saveAndFlush(profile));
    }

    @Override
    @Transactional
    public void deleteMyPhoto(Long userId) {
        CustomerProfile profile = findProfile(userId);
        String oldReference = profile.getProfilePhotoReference();
        if (oldReference == null) return;
        profile.setProfilePhotoReference(null);
        registerPhotoCleanup(null, oldReference);
        profileRepository.save(profile);
    }

    @Override
    @Transactional(readOnly = true)
    public ProfilePhotoContent getMyPhoto(Long userId) {
        String reference = findProfile(userId).getProfilePhotoReference();
        if (reference == null) throw new ProfilePhotoNotFoundException();
        String extension = extensionOf(reference);
        String contentType = switch (extension) {
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".png" -> "image/png";
            default -> throw new ProfilePhotoNotFoundException();
        };
        try {
            return new ProfilePhotoContent(storageService.readPrivate(reference), contentType);
        } catch (IOException exception) {
            throw new ProfilePhotoNotFoundException();
        }
    }

    private CustomerProfile findProfile(Long userId) {
        return profileRepository.findByUserId(userId).orElseThrow(CustomerProfileNotFoundException::new);
    }

    private void validatePhoto(MultipartFile photo) {
        if (photo == null || photo.isEmpty()) throw new InvalidDocumentException("A profile photo is required.");
        if (photo.getSize() > maxPhotoBytes) throw new ProfilePhotoTooLargeException();
        String extension = extensionOf(photo.getOriginalFilename());
        if (!PHOTO_EXTENSIONS.contains(extension)) {
            throw new UnsupportedProfilePhotoException("Only valid JPEG and PNG profile photos are supported.");
        }
        String declaredType = photo.getContentType();
        if (declaredType != null && !declaredType.equalsIgnoreCase("image/jpeg")
                && !declaredType.equalsIgnoreCase("image/jpg") && !declaredType.equalsIgnoreCase("image/png")) {
            throw new UnsupportedProfilePhotoException("Only JPEG and PNG profile photos are supported.");
        }
        validateImageContent(photo, extension);
    }

    private void validateImageContent(MultipartFile photo, String extension) {
        try (InputStream input = photo.getInputStream();
                javax.imageio.stream.ImageInputStream imageInput = javax.imageio.ImageIO.createImageInputStream(input)) {
            if (imageInput == null) throw new UnsupportedProfilePhotoException("Uploaded file is not a supported image.");
            var readers = javax.imageio.ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) throw new UnsupportedProfilePhotoException("Uploaded file is not a valid JPEG or PNG image.");
            var reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                boolean extensionMatches = extension.equals(".png") ? format.equals("png")
                        : format.equals("jpeg") || format.equals("jpg");
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (!extensionMatches || pixels <= 0 || pixels > 25_000_000L) {
                    throw new UnsupportedProfilePhotoException("Uploaded image format or dimensions are not supported.");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new InvalidDocumentException("Profile photo could not be read.");
        }
    }

    private void registerPhotoCleanup(String newReference, String oldReference) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Profile photo changes require a transaction.");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                if (oldReference != null && !oldReference.equals(newReference)) storageService.delete(oldReference);
            }

            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED && newReference != null) storageService.delete(newReference);
            }
        });
    }

    private CustomerProfileResponse toResponse(CustomerProfile profile) {
        User user = profile.getUser();
        String firstName = profile.getFirstName();
        String lastName = profile.getLastName();
        if (firstName == null || lastName == null) {
            String[] parts = user.getFullName().trim().split("\\s+", 2);
            if (firstName == null) firstName = parts[0];
            if (lastName == null) lastName = parts.length > 1 ? parts[1] : "";
        }
        String photoUrl = profile.getProfilePhotoReference() == null ? null : "/api/customer/profile/photo";
        return new CustomerProfileResponse(profile.getId(), firstName, lastName, user.getEmail(),
                user.getPhoneNumber(), profile.getGender(), profile.getDateOfBirth(), photoUrl,
                Boolean.TRUE.equals(user.getIsActive()) ? "ACTIVE" : "INACTIVE",
                profile.getCreatedAt(), profile.getUpdatedAt());
    }

    private String extensionOf(String filename) {
        if (filename == null) return "";
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot).toLowerCase(Locale.ROOT);
    }
}
