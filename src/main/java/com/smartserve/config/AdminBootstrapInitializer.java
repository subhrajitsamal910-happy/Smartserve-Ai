package com.smartserve.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.DependsOn;
import org.springframework.core.annotation.Order;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.repository.RoleRepository;
import com.smartserve.repository.UserRepository;
import com.smartserve.util.PasswordPolicy;

@Component
@DependsOn("dataInitializer")
@Order(2)
public class AdminBootstrapInitializer implements CommandLineRunner {
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final boolean enabled;
    private final String email;
    private final String name;
    private final String password;

    public AdminBootstrapInitializer(UserRepository users, RoleRepository roles, PasswordEncoder encoder,
            @Value("${smartserve.admin.bootstrap.enabled:false}") boolean enabled,
            @Value("${smartserve.admin.bootstrap.email:}") String email,
            @Value("${smartserve.admin.bootstrap.name:}") String name,
            @Value("${smartserve.admin.bootstrap.password:}") String password) {
        this.users=users;this.roles=roles;this.encoder=encoder;this.enabled=enabled;this.email=email;this.name=name;this.password=password;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!enabled) return;
        if (email.isBlank() || name.isBlank() || password.isBlank())
            throw new IllegalStateException("Admin bootstrap is enabled but required credentials are not configured.");
        PasswordPolicy.validate(password,password);
        var adminRole = roles.findByNameForUpdate(RoleName.ADMIN)
                .orElseThrow(()->new IllegalStateException("ADMIN role was not initialized."));
        if (users.countByRole_Name(RoleName.ADMIN)>0) return;
        String normalizedEmail=email.trim().toLowerCase(java.util.Locale.ROOT);
        if (users.existsByEmail(normalizedEmail)) throw new IllegalStateException("Configured admin email is already assigned to another account.");
        User admin=new User();admin.setFullName(name.trim());admin.setEmail(normalizedEmail);admin.setPassword(encoder.encode(password));
        admin.setIsActive(true);admin.setRole(adminRole);
        users.save(admin);
    }
}
