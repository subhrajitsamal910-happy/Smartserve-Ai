package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import java.util.Optional;

import com.smartserve.entity.ProviderProfile;

public interface ProviderProfileRepository extends JpaRepository<ProviderProfile, Long>, JpaSpecificationExecutor<ProviderProfile> {
	@EntityGraph(attributePaths = "user")
	Optional<ProviderProfile> findByUserId(Long userId);

	@Override
	@EntityGraph(attributePaths = "user")
	Page<ProviderProfile> findAll(Specification<ProviderProfile> specification, Pageable pageable);

	@Override
	@EntityGraph(attributePaths = "user")
	Optional<ProviderProfile> findById(Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@EntityGraph(attributePaths = "user")
	@Query("select p from ProviderProfile p where p.id = :id")
	Optional<ProviderProfile> findByIdForAdminUpdate(@Param("id") Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@EntityGraph(attributePaths = "user")
	@Query("select p from ProviderProfile p where p.id = :id")
	Optional<ProviderProfile> findByIdForBookingUpdate(@Param("id") Long id);

	long countByApprovalStatus(com.smartserve.entity.ProviderApprovalStatus status);

	long countBySuspendedAtIsNotNull();
}
