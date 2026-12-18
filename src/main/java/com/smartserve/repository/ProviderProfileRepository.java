package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.Optional;

import com.smartserve.entity.ProviderProfile;

public interface ProviderProfileRepository extends JpaRepository<ProviderProfile, Long> {
	@EntityGraph(attributePaths = "user")
	Optional<ProviderProfile> findByUserId(Long userId);
}
