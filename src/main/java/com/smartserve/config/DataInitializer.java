package com.smartserve.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.core.annotation.Order;

import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;
import com.smartserve.repository.RoleRepository;

@Component
@Order(1)
public class DataInitializer implements CommandLineRunner {

    private static final Map<RoleName, String> DEFAULT_ROLES = Map.of(
            RoleName.ADMIN, "Administrator with full system access",
            RoleName.USER, "Standard application user",
            RoleName.SERVICE_PROVIDER, "Registered service provider awaiting approval",
            RoleName.SUPPORT_AGENT, "Customer support agent");

    private final RoleRepository roleRepository;

    public DataInitializer(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        List<Role> missingRoles = new ArrayList<>();
        DEFAULT_ROLES.forEach((name, description) -> {
            if (roleRepository.findByName(name).isEmpty()) {
                missingRoles.add(new Role(name, description));
            }
        });
        roleRepository.saveAll(missingRoles);
    }
}