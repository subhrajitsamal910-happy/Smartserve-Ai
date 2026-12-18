package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.Optional;

import com.smartserve.entity.CustomerProfile;

public interface CustomerProfileRepository extends JpaRepository<CustomerProfile, Long> {
	@EntityGraph(attributePaths = "user")
	Optional<CustomerProfile> findByUserId(Long userId);
}
