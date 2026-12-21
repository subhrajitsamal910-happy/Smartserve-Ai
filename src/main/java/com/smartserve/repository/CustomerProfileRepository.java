package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import java.util.Optional;

import com.smartserve.entity.CustomerProfile;

public interface CustomerProfileRepository extends JpaRepository<CustomerProfile, Long>, JpaSpecificationExecutor<CustomerProfile> {
	@EntityGraph(attributePaths = "user")
	Optional<CustomerProfile> findByUserId(Long userId);

	@Override
	@EntityGraph(attributePaths = "user")
	Page<CustomerProfile> findAll(Specification<CustomerProfile> specification, Pageable pageable);

	@Override
	@EntityGraph(attributePaths = "user")
	Optional<CustomerProfile> findById(Long id);
}
