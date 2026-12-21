package com.smartserve.repository;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import com.smartserve.entity.BookingStatusHistory;

public interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistory, Long> {
    @EntityGraph(attributePaths = "changedBy")
    List<BookingStatusHistory> findAllByBookingIdOrderByChangedAtAscIdAsc(Long bookingId);
}
