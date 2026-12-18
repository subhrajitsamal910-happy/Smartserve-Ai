package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

import com.smartserve.entity.ProviderDocument;
import com.smartserve.entity.ProviderDocumentType;

public interface ProviderDocumentRepository extends JpaRepository<ProviderDocument, Long> {
	List<ProviderDocument> findAllByProviderProfileIdOrderByUploadedAtDesc(Long providerProfileId);
	Optional<ProviderDocument> findByIdAndProviderProfileUserId(Long id, Long userId);
	Optional<ProviderDocument> findTopByProviderProfileIdAndDocumentTypeOrderByIdDesc(
			Long providerProfileId, ProviderDocumentType documentType);
	Optional<ProviderDocument> findTopByProviderProfileIdAndDocumentTypeAndVerificationStatusOrderByIdDesc(
			Long providerProfileId, ProviderDocumentType documentType,
			com.smartserve.entity.ProviderDocumentStatus verificationStatus);

	@EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "reviewedBy", "replacesDocument"})
	@Query("select d from ProviderDocument d where d.verificationStatus = com.smartserve.entity.ProviderDocumentStatus.PENDING "
			+ "and d.archivedAt is null and d.documentType <> com.smartserve.entity.ProviderDocumentType.PROFILE_PHOTO "
			+ "order by d.uploadedAt asc")
	List<ProviderDocument> findPendingForReview();

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "reviewedBy", "replacesDocument"})
	@Query("select d from ProviderDocument d where d.id = :id")
	Optional<ProviderDocument> findByIdForReview(@Param("id") Long id);
}
