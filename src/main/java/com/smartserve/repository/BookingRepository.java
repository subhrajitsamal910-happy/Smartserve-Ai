package com.smartserve.repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.smartserve.entity.Booking;
import com.smartserve.entity.BookingStatus;
import jakarta.persistence.LockModeType;

public interface BookingRepository extends JpaRepository<Booking, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Booking> {
    @EntityGraph(attributePaths = {"customer", "provider", "provider.user", "providerService", "providerService.category"})
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findDetailedById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"customer", "provider", "provider.user", "providerService", "providerService.category"})
    @Override
    Page<Booking> findAll(Specification<Booking> specification, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "provider", "provider.user", "providerService", "providerService.category"})
    @Query("select b from Booking b where b.id = :id and b.customer.id = :customerId")
    Optional<Booking> findOwnedByCustomer(@Param("id") Long id, @Param("customerId") Long customerId);

    @EntityGraph(attributePaths = {"customer", "provider", "provider.user", "providerService", "providerService.category"})
    @Query("select b from Booking b where b.id = :id and b.provider.user.id = :providerUserId")
    Optional<Booking> findOwnedByProvider(@Param("id") Long id, @Param("providerUserId") Long providerUserId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"customer", "provider", "provider.user", "providerService", "providerService.category"})
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.provider.id = :providerId and b.bookingDate = :date "
            + "and b.status in :statuses and b.id <> :excludedId and b.startTime < :endTime and b.endTime > :startTime")
    List<Booking> findOverlappingForUpdate(@Param("providerId") Long providerId, @Param("date") LocalDate date,
            @Param("statuses") List<BookingStatus> statuses, @Param("excludedId") Long excludedId,
            @Param("startTime") LocalTime startTime, @Param("endTime") LocalTime endTime);

    @Query("select b.status as status, count(b) as total from Booking b group by b.status")
    List<BookingStatusCount> countGroupedByStatus();

    interface BookingStatusCount {
        BookingStatus getStatus();
        long getTotal();
    }
}
