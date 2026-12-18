package com.smartserve.serviceimpl;

import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.dto.request.CustomerRegisterRequest;
import com.smartserve.dto.response.CustomerRegisterResponse;
import com.smartserve.entity.CustomerProfile;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.exception.DuplicateEmailException;
import com.smartserve.exception.RoleNotFoundException;
import com.smartserve.repository.CustomerProfileRepository;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.service.CustomerRegistrationService;
import com.smartserve.service.EmailVerificationService;
import com.smartserve.util.PasswordPolicy;

@Service
public class CustomerRegistrationServiceImpl implements CustomerRegistrationService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final CustomerProfileRepository customerProfileRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailVerificationService emailVerificationService;

    public CustomerRegistrationServiceImpl(UserRepository userRepository, RoleRepository roleRepository,
            CustomerProfileRepository customerProfileRepository, PasswordEncoder passwordEncoder,
            EmailVerificationService emailVerificationService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.customerProfileRepository = customerProfileRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailVerificationService = emailVerificationService;
    }

    @Override
    @Transactional
    public CustomerRegisterResponse register(CustomerRegisterRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        PasswordPolicy.validate(request.getPassword(), request.getConfirmPassword());
        if (userRepository.existsByEmail(email)) throw new DuplicateEmailException();

        emailVerificationService.consumeVerifiedToken(email, request.getRegistrationVerificationToken());

        User user = new User();
        user.setFullName(request.getFullName().trim());
        user.setEmail(email);
        user.setPhoneNumber(request.getMobileNumber().trim());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setIsActive(true);
        user.setRole(roleRepository.findByName(RoleName.USER)
                .orElseThrow(() -> new RoleNotFoundException("USER")));
        user = userRepository.save(user);

        CustomerProfile profile = new CustomerProfile();
        profile.setUser(user);
        profile.setAddress(request.getAddress().trim());
        profile.setAlternateMobileNumber(blankToNull(request.getAlternateMobileNumber()));
        customerProfileRepository.save(profile);

        return new CustomerRegisterResponse(user.getId(), user.getFullName(), user.getEmail(),
                user.getPhoneNumber(), "USER", "ACTIVE");
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
