package com.smartserve.serviceimpl;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.smartserve.dto.request.ProviderRegisterRequest;
import com.smartserve.dto.response.ProviderRegisterResponse;
import com.smartserve.entity.IdentityVerificationStatus;
import com.smartserve.entity.ProviderApprovalStatus;
import com.smartserve.entity.ProviderDocument;
import com.smartserve.entity.ProviderDocumentType;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.ProviderService;
import com.smartserve.entity.ProviderTermsAcceptance;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.exception.DuplicateEmailException;
import com.smartserve.exception.InvalidDocumentException;
import com.smartserve.exception.InvalidRegistrationRequestException;
import com.smartserve.exception.RoleNotFoundException;
import com.smartserve.exception.TermsNotAcceptedException;
import com.smartserve.repository.ProviderDocumentRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.ProviderServiceRepository;
import com.smartserve.repository.ProviderTermsAcceptanceRepository;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.EmailVerificationService;
import com.smartserve.service.IdentityVerificationService;
import com.smartserve.service.ProviderRegistrationService;
import com.smartserve.service.SecureFileStorageService;
import com.smartserve.util.PasswordPolicy;
import com.smartserve.notification.enums.NotificationType;
import com.smartserve.notification.service.NotificationRequestedEvent;

@Service
public class ProviderRegistrationServiceImpl implements ProviderRegistrationService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderServiceRepository providerServiceRepository;
    private final ProviderDocumentRepository providerDocumentRepository;
    private final ProviderTermsAcceptanceRepository termsRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailVerificationService emailVerificationService;
    private final IdentityVerificationService identityVerificationService;
    private final SecureFileStorageService fileStorageService;
    private final String currentTermsVersion;
    private final ApplicationEventPublisher events;

    public ProviderRegistrationServiceImpl(UserRepository userRepository, RoleRepository roleRepository,
            ProviderProfileRepository providerProfileRepository, ProviderServiceRepository providerServiceRepository,
            ProviderDocumentRepository providerDocumentRepository, ProviderTermsAcceptanceRepository termsRepository,
            PasswordEncoder passwordEncoder, EmailVerificationService emailVerificationService,
            IdentityVerificationService identityVerificationService, SecureFileStorageService fileStorageService,
            @Value("${smartserve.registration.terms-version}") String currentTermsVersion,
            ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.providerProfileRepository = providerProfileRepository;
        this.providerServiceRepository = providerServiceRepository;
        this.providerDocumentRepository = providerDocumentRepository;
        this.termsRepository = termsRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailVerificationService = emailVerificationService;
        this.identityVerificationService = identityVerificationService;
        this.fileStorageService = fileStorageService;
        this.currentTermsVersion = currentTermsVersion;
        this.events = events;
    }

    @Override
    @Transactional
    public ProviderRegisterResponse register(ProviderRegisterRequest request, MultipartFile profilePhoto,
            MultipartFile governmentIdDocument, MultipartFile businessRegistrationDocument) {
        if (request.getPersonal() == null || request.getBusiness() == null || request.getAddress() == null
                || request.getService() == null || request.getIdentity() == null || request.getTerms() == null) {
            throw new InvalidRegistrationRequestException("Complete provider registration data is required.");
        }

        String email = request.getPersonal().getEmail().trim().toLowerCase(Locale.ROOT);
        PasswordPolicy.validate(request.getPassword(), request.getConfirmPassword());
        if (userRepository.existsByEmail(email)) throw new DuplicateEmailException();

        if (!request.getTerms().isAccepted()) {
            throw new TermsNotAcceptedException("Terms and Conditions must be accepted.");
        }
        if (!currentTermsVersion.equals(request.getTerms().getTermsVersion())) {
            throw new TermsNotAcceptedException("Submitted terms version is not the currently published version.");
        }

        identityVerificationService.validateVerifiedIdentity(email,
                request.getIdentity().getAadhaarVerificationReference());

        validateProfilePhoto(profilePhoto);
        if (governmentIdDocument == null || governmentIdDocument.isEmpty()) {
            throw new InvalidDocumentException("Government ID document is required.");
        }

        emailVerificationService.consumeVerifiedToken(email, request.getRegistrationVerificationToken());

        List<String> storedReferences = new ArrayList<>();
        try {
            String profileRef = fileStorageService.storePrivate(profilePhoto, "provider-profile-photos");
            storedReferences.add(profileRef);
            String governmentRef = fileStorageService.storePrivate(governmentIdDocument, "provider-government-ids");
            storedReferences.add(governmentRef);
            String businessRef = null;
            if (businessRegistrationDocument != null && !businessRegistrationDocument.isEmpty()) {
                businessRef = fileStorageService.storePrivate(businessRegistrationDocument, "provider-business-documents");
                storedReferences.add(businessRef);
            }

            User user = new User();
            user.setFullName(request.getPersonal().getFullName().trim());
            user.setEmail(email);
            user.setPhoneNumber(request.getPersonal().getMobileNumber().trim());
            user.setPassword(passwordEncoder.encode(request.getPassword()));
            user.setIsActive(true);
            user.setRole(roleRepository.findByName(RoleName.SERVICE_PROVIDER)
                    .orElseThrow(() -> new RoleNotFoundException("SERVICE_PROVIDER")));
            user = userRepository.save(user);

            ProviderProfile profile = new ProviderProfile();
            profile.setUser(user);
            profile.setAlternateMobileNumber(blankToNull(request.getPersonal().getAlternateMobileNumber()));
            profile.setBusinessName(request.getBusiness().getBusinessName().trim());
            profile.setBusinessType(request.getBusiness().getBusinessType().trim());
            profile.setBusinessDescription(request.getBusiness().getBusinessDescription().trim());
            profile.setYearsOfExperience(request.getBusiness().getYearsOfExperience());
            profile.setBusinessContactNumber(blankToNull(request.getBusiness().getBusinessContactNumber()));
            profile.setBusinessEmail(blankToNull(request.getBusiness().getBusinessEmail()));
            profile.setWebsite(blankToNull(request.getBusiness().getWebsite()));
            profile.setHouseBuildingNumber(request.getAddress().getHouseBuildingNumber().trim());
            profile.setStreetArea(request.getAddress().getStreetArea().trim());
            profile.setCity(request.getAddress().getCity().trim());
            profile.setState(request.getAddress().getState().trim());
            profile.setPinCode(request.getAddress().getPinCode().trim());
            profile.setGovernmentIdType(request.getAddress().getGovernmentIdType().trim());
            profile.setGovernmentIdNumberMasked(maskGovernmentId(request.getAddress().getGovernmentIdType(),
                    request.getAddress().getGovernmentIdNumber()));
            profile.setApprovalStatus(ProviderApprovalStatus.PENDING);
            profile.setIdentityVerificationStatus(IdentityVerificationStatus.VERIFIED);
            profile.setIdentityVerificationReference(request.getIdentity().getAadhaarVerificationReference());
            profile = providerProfileRepository.save(profile);

            ProviderService providerService = new ProviderService();
            providerService.setProviderProfile(profile);
            providerService.setServiceCategory(request.getService().getServiceCategory().trim());
            providerService.setSpecificServicesOffered(request.getService().getSpecificServicesOffered().trim());
            providerService.setServiceDescription(request.getService().getServiceDescription().trim());
            providerService.setServiceLocation(request.getService().getServiceLocation().trim());
            providerService.setServiceCoverageArea(request.getService().getServiceCoverageArea().trim());
            providerService.setStartingPrice(request.getService().getStartingPrice());
            providerService.setWorkingDays(request.getService().getWorkingDays().trim());
            providerService.setWorkingHours(request.getService().getWorkingHours().trim());
            providerService.setHomeServiceAvailable(request.getService().getHomeServiceAvailable());
            providerServiceRepository.save(providerService);

            saveDocument(profile, ProviderDocumentType.PROFILE_PHOTO, profileRef, profilePhoto);
            saveDocument(profile, ProviderDocumentType.GOVERNMENT_ID, governmentRef, governmentIdDocument);
            if (businessRef != null) {
                saveDocument(profile, ProviderDocumentType.BUSINESS_REGISTRATION, businessRef, businessRegistrationDocument);
            }

            ProviderTermsAcceptance acceptance = new ProviderTermsAcceptance();
            acceptance.setProviderProfile(profile);
            acceptance.setTermsVersion(currentTermsVersion);
            acceptance.setAccepted(true);
            acceptance.setAcceptedAt(LocalDateTime.now(ZoneOffset.UTC));
            termsRepository.save(acceptance);

            events.publishEvent(new NotificationRequestedEvent(user.getId(), "registration:" + user.getId(),
                    "Registration successful", "Your Smart Serve AI provider account has been created and is awaiting review.",
                    NotificationType.REGISTRATION_SUCCESS, "USER", user.getId(),
                    "Welcome to Smart Serve AI", "Your provider account registration is complete and is awaiting review."));

            return new ProviderRegisterResponse(user.getId(), user.getFullName(), user.getEmail(),
                    "SERVICE_PROVIDER", "PENDING");
        } catch (RuntimeException | Error e) {
            storedReferences.forEach(fileStorageService::delete);
            throw e;
        } catch (Exception e) {
            storedReferences.forEach(fileStorageService::delete);
            throw new InvalidDocumentException("Unable to securely store uploaded document.");
        }
    }

    private void validateProfilePhoto(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new InvalidDocumentException("Profile photo is mandatory.");
        if (file.getSize() > 5 * 1024 * 1024) throw new InvalidDocumentException("Profile photo exceeds 5 MB.");
        String type = file.getContentType();
        if (type == null || !(type.equalsIgnoreCase("image/jpeg") || type.equalsIgnoreCase("image/png")
                || type.equalsIgnoreCase("image/jpg"))) {
            throw new InvalidDocumentException("Profile photo must be JPEG or PNG.");
        }
    }

    private void saveDocument(ProviderProfile profile, ProviderDocumentType type, String reference,
            MultipartFile file) {
        ProviderDocument document = new ProviderDocument();
        document.setProviderProfile(profile);
        document.setDocumentType(type);
        document.setStorageReference(reference);
        document.setOriginalFileName(file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename());
        document.setContentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType());
        document.setFileSize(file.getSize());
        document.setUploadedAt(LocalDateTime.now(ZoneOffset.UTC));
        providerDocumentRepository.save(document);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String maskGovernmentId(String type, String number) {
        if (number == null || number.isBlank()) {
            if (type != null && type.toUpperCase().contains("AADHAAR")) return "************";
            return null;
        }
        String digits = number.replaceAll("[^0-9A-Za-z]", "");
        if (digits.isEmpty()) return null;
        int visible = Math.min(4, digits.length());
        return "*".repeat(digits.length() - visible) + digits.substring(digits.length() - visible);
    }
}