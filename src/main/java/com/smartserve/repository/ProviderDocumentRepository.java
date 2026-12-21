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
	@EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "reviewedBy", "replacesDocument"})
	List<ProviderDocument> findAllByProviderProfileIdAndArchivedAtIsNullOrderByUploadedAtDesc(Long providerProfileId);
	@EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "reviewedBy", "replacesDocument"})
	Optional<ProviderDocument> findByIdAndProviderProfileIdAndArchivedAtIsNull(Long id, Long providerProfileId);
	Optional<ProviderDocument> findTopByProviderProfileIdAndDocumentTypeAndArchivedAtIsNullOrderByIdDesc(
			Long providerProfileId, ProviderDocumentType documentType);
	long countByVerificationStatusAndArchivedAtIsNullAndDocumentTypeNot(
			com.smartserve.entity.ProviderDocumentStatus status, ProviderDocumentType excludedType);
	long countByArchivedAtIsNullAndDocumentTypeNot(ProviderDocumentType excludedType);
	Optional<ProviderDocument> findTopByProviderProfileIdAndDocumentTypeOrderByIdDesc(
			Long providerProfileId, ProviderDocumentType documentType);
	Optional<ProviderDocument> findTopByProviderProfileIdAndDocumentTypeAndVerificationStatusOrderByIdDesc(
			Long providerProfileId, ProviderDocumentType documentType,
			com.smartserve.entity.ProviderDocumentStatus verificationStatus);
	Optional<ProviderDocument> findTopByProviderProfileIdAndDocumentTypeInAndArchivedAtIsNullOrderByIdDesc(
			Long providerProfileId, List<ProviderDocumentType> documentTypes);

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
