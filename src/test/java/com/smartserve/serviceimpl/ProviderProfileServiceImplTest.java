package com.smartserve.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.smartserve.dto.request.ProviderProfileUpdateRequest;
import com.smartserve.entity.Gender;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.ProviderService;
import com.smartserve.entity.User;
import com.smartserve.repository.IdentityVerificationRecordRepository;
import com.smartserve.repository.ProviderDocumentRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.ProviderServiceRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.SecureFileStorageService;

@ExtendWith(MockitoExtension.class)
class ProviderProfileServiceImplTest {
    @Mock private ProviderProfileRepository profileRepository;
    @Mock private ProviderDocumentRepository documentRepository;
    @Mock private ProviderServiceRepository providerServiceRepository;
    @Mock private IdentityVerificationRecordRepository identityRepository;
    @Mock private UserRepository userRepository;
    @Mock private SecureFileStorageService storageService;
    private ProviderProfileServiceImpl service;

    private ProviderProfile profile;
    private ProviderService providerService;

    @BeforeEach
    void setUp() {
        service = new ProviderProfileServiceImpl(profileRepository, documentRepository, providerServiceRepository,
                identityRepository, userRepository, storageService, 5 * 1024 * 1024L, 10 * 1024 * 1024L);
        User user = new User();
        user.setId(40L);
        user.setEmail("provider@example.test");
        user.setFullName("Old Provider");
        user.setPhoneNumber("1234567890");
        user.setIsActive(true);
        profile = new ProviderProfile();
        profile.setId(50L);
        profile.setUser(user);
        profile.setFirstName("Old");
        profile.setLastName("Provider");
        profile.setBusinessName("Provider Business");
        profile.setBusinessDescription("Existing bio");
        profile.setYearsOfExperience(4);
        profile.setQualification("Existing qualification");
        profile.setState("Old state");
        profile.setCity("Old city");
        profile.setStreetArea("Old area");
        profile.setPinCode("12345");
        providerService = new ProviderService();
        providerService.setSpecificServicesOffered("Existing skill");
        when(profileRepository.findByUserId(40L)).thenReturn(Optional.of(profile));
        when(providerServiceRepository.findAllByProviderProfileId(50L)).thenReturn(List.of(providerService));
        when(documentRepository.findAllByProviderProfileIdOrderByUploadedAtDesc(50L)).thenReturn(List.of());
        when(profileRepository.saveAndFlush(profile)).thenReturn(profile);
    }

    @Test
    void omittedOptionalBioAndQualificationPreserveExistingValues() {
        ProviderProfileUpdateRequest request = validRequest();
        request.setProfessionalBio(null);
        request.setQualification(null);

        service.updateMyProfile(40L, request);

        assertEquals("Existing bio", profile.getBusinessDescription());
        assertEquals("Existing qualification", profile.getQualification());
        assertEquals("New City", profile.getCity());
        assertEquals("New skill", providerService.getSpecificServicesOffered());
        verify(profileRepository).saveAndFlush(profile);
    }

    @Test
    void suppliedOptionalFieldsAreUpdated() {
        ProviderProfileUpdateRequest request = validRequest();
        request.setProfessionalBio("  Updated bio  ");
        request.setQualification("  Updated qualification  ");

        service.updateMyProfile(40L, request);

        assertEquals("Updated bio", profile.getBusinessDescription());
        assertEquals("Updated qualification", profile.getQualification());
    }

    private ProviderProfileUpdateRequest validRequest() {
        ProviderProfileUpdateRequest request = new ProviderProfileUpdateRequest();
        request.setFirstName("New");
        request.setLastName("Provider");
        request.setPhoneNumber("9876543210");
        request.setGender(Gender.OTHER);
        request.setDateOfBirth(java.time.LocalDate.of(1990, 1, 1));
        request.setExperienceYears(8);
        request.setSkills(List.of("New skill"));
        request.setState("New state");
        request.setCity("New City");
        request.setArea("New area");
        request.setPostalCode("54321");
        return request;
    }
}
