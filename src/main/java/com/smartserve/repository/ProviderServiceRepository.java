package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.List;

import com.smartserve.entity.ProviderService;

public interface ProviderServiceRepository extends JpaRepository<ProviderService, Long>, JpaSpecificationExecutor<ProviderService> {
	List<ProviderService> findAllByProviderProfileId(Long providerProfileId);

	@EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "category"})
	@Override
	Page<ProviderService> findAll(Specification<ProviderService> specification, Pageable pageable);

	@EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "category"})
	@Override
	Optional<ProviderService> findById(Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "category"})
	@Query("select s from ProviderService s where s.id = :id and s.providerProfile.user.id = :userId")
	Optional<ProviderService> findOwnedForUpdate(@Param("id") Long id, @Param("userId") Long userId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "category"})
	@Query("select s from ProviderService s where s.id = :id")
	Optional<ProviderService> findByIdForBooking(@Param("id") Long id);
}
