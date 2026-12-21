package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;

import com.smartserve.entity.AdminAuditLog;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, Long>, JpaSpecificationExecutor<AdminAuditLog> {
	long countByAdmin_Id(Long adminId);

	@Override
	@EntityGraph(attributePaths = "admin")
	Page<AdminAuditLog> findAll(Specification<AdminAuditLog> specification, Pageable pageable);
}
