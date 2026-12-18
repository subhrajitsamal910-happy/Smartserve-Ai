package com.smartserve.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.smartserve.entity.Role;
import com.smartserve.entity.RoleName;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByName(RoleName name);
}
