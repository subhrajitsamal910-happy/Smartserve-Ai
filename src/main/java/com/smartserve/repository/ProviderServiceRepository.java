package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

import com.smartserve.entity.ProviderService;

public interface ProviderServiceRepository extends JpaRepository<ProviderService, Long> {
	List<ProviderService> findAllByProviderProfileId(Long providerProfileId);
}
