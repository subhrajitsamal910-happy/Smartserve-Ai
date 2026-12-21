package com.smartserve.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.smartserve.dto.request.CreateBookingRequest;
import com.smartserve.dto.response.BookingResponse;
import com.smartserve.dto.response.BookingStatisticsResponse;
import com.smartserve.dto.response.BookingStatusHistoryResponse;
import com.smartserve.entity.Booking;
import com.smartserve.entity.BookingStatus;
import com.smartserve.entity.BookingStatusHistory;
import com.smartserve.entity.CustomerProfile;
import com.smartserve.entity.PricingType;
import com.smartserve.entity.ProviderApprovalStatus;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.ProviderService;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.User;
import com.smartserve.exception.MarketplaceConflictException;
import com.smartserve.exception.MarketplaceResourceNotFoundException;
import com.smartserve.repository.BookingRepository;
import com.smartserve.repository.BookingStatusHistoryRepository;
import com.smartserve.repository.CustomerProfileRepository;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.ProviderServiceRepository;
import com.smartserve.repository.ServiceCategoryRepository;
import com.smartserve.repository.UserRepository;

@Service
public class BookingManagementService {
    private static final Logger LOGGER = LoggerFactory.getLogger(BookingManagementService.class);
    private static final List<BookingStatus> SLOT_BLOCKING_STATUSES = List.of(
            BookingStatus.ACCEPTED, BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS);
    private static final List<BookingStatus> CANCELLABLE_STATUSES = List.of(
            BookingStatus.PENDING, BookingStatus.ACCEPTED, BookingStatus.CONFIRMED);
    private final BookingRepository bookings;
    private final BookingStatusHistoryRepository history;
    private final CustomerProfileRepository customers;
    private final ProviderProfileRepository providers;
    private final ProviderServiceRepository services;
    private final ServiceCategoryRepository categories;
    private final UserRepository users;
    private final ApplicationEventPublisher events;

    public BookingManagementService(BookingRepository bookings, BookingStatusHistoryRepository history,
            CustomerProfileRepository customers, ProviderProfileRepository providers,
            ProviderServiceRepository services, ServiceCategoryRepository categories, UserRepository users,
            ApplicationEventPublisher events) {
        this.bookings = bookings;
        this.history = history;
        this.customers = customers;
        this.providers = providers;
        this.services = services;
        this.categories = categories;
        this.users = users;
        this.events = events;
    }

    @Transactional
    public BookingResponse create(Long customerId, CreateBookingRequest request) {
        User customer = activeUser(customerId, RoleName.USER);
        CustomerProfile profile = customers.findByUserId(customerId)
                .orElseThrow(() -> new MarketplaceConflictException("Complete a customer profile before booking."));
        if (profile.getAddress() == null || profile.getAddress().isBlank()) {
            throw new MarketplaceConflictException("A complete customer profile is required before booking.");
        }
        if (!request.getPreferredBookingDate().isAfter(LocalDate.now(ZoneOffset.UTC))
                && !request.getPreferredBookingDate().equals(LocalDate.now(ZoneOffset.UTC))) {
            throw new IllegalArgumentException("Booking date must be today or in the future.");
        }
        if (!request.getPreferredEndTime().isAfter(request.getPreferredStartTime())) {
            throw new IllegalArgumentException("Booking end time must be after its start time.");
        }
        if (request.getPreferredBookingDate().equals(LocalDate.now(ZoneOffset.UTC))
                && !request.getPreferredStartTime().isAfter(LocalTime.now(ZoneOffset.UTC))) {
            throw new IllegalArgumentException("A booking start time must be in the future.");
        }

        ProviderService service = services.findByIdForBooking(request.getServiceId())
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Service"));
        if (!Boolean.TRUE.equals(service.getActive()) || service.getCategory() == null
                || !Boolean.TRUE.equals(service.getCategory().getActive())) {
            throw new MarketplaceConflictException("The selected service or category is inactive.");
        }
        if (categories.findByIdForUpdate(service.getCategory().getId())
                .filter(category -> Boolean.TRUE.equals(category.getActive())).isEmpty()) {
            throw new MarketplaceConflictException("The selected service category is inactive.");
        }
        ProviderProfile provider = providers.findByIdForBookingUpdate(service.getProviderProfile().getId())
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Provider"));
        ensureEligibleProvider(provider);

        Booking booking = new Booking();
        booking.setBookingReference("SS-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase());
        booking.setCustomer(customer);
        booking.setProvider(provider);
        booking.setProviderService(service);
        booking.setBookingDate(request.getPreferredBookingDate());
        booking.setStartTime(request.getPreferredStartTime());
        booking.setEndTime(request.getPreferredEndTime());
        booking.setServiceAddress(request.getServiceAddress().trim());
        booking.setCustomerNotes(blankToNull(request.getCustomerNotes()));
        booking.setAdditionalRequirements(blankToNull(request.getAdditionalRequirements()));
        booking.setBookingPrice(service.getStartingPrice());
        booking.setPricingType(service.getPricingType() == null ? PricingType.STARTING_FROM : service.getPricingType());
        booking.setStatus(BookingStatus.PENDING);
        booking = bookings.saveAndFlush(booking);
        appendHistory(booking, null, BookingStatus.PENDING, customer, "Booking request created.");
        publishAfterCommit(booking);
        return response(booking);
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> customerBookings(Long customerId, BookingStatus status, int page, int size,
            String sortBy, String direction) {
        activeUser(customerId, RoleName.USER);
        Specification<Booking> spec = (root, query, cb) -> cb.equal(root.get("customer").get("id"), customerId);
        if (status != null) spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        return bookings.findAll(spec, pageRequest(page, size, sortBy, direction)).map(this::response);
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> providerBookings(Long providerUserId, BookingStatus status, int page, int size,
            String sortBy, String direction) {
        activeUser(providerUserId, RoleName.SERVICE_PROVIDER);
        if (providers.findByUserId(providerUserId).isEmpty()) throw new MarketplaceResourceNotFoundException("Provider profile");
        Specification<Booking> spec = (root, query, cb) -> cb.equal(root.get("provider").get("user").get("id"), providerUserId);
        if (status != null) spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        return bookings.findAll(spec, pageRequest(page, size, sortBy, direction)).map(this::response);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public Page<BookingResponse> adminBookings(Long adminId, BookingStatus status, Long customerId, Long providerId,
            LocalDate from, LocalDate to, Long bookingId, int page, int size, String sortBy, String direction) {
        activeUser(adminId, RoleName.ADMIN);
        if (page < 0 || size < 1) throw new IllegalArgumentException("Page must be non-negative and size positive.");
        if (from != null && to != null && from.isAfter(to)) throw new IllegalArgumentException("Start date must not be after end date.");
        Specification<Booking> spec = (root, query, cb) -> cb.conjunction();
        if (status != null) spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        if (customerId != null) spec = spec.and((root, query, cb) -> cb.equal(root.get("customer").get("id"), customerId));
        if (providerId != null) spec = spec.and((root, query, cb) -> cb.equal(root.get("provider").get("id"), providerId));
        if (from != null) spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("bookingDate"), from));
        if (to != null) spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("bookingDate"), to));
        if (bookingId != null) spec = spec.and((root, query, cb) -> cb.equal(root.get("id"), bookingId));
        return bookings.findAll(spec, pageRequest(page, size, sortBy, direction)).map(this::response);
    }

    @Transactional(readOnly = true)
    public BookingResponse customerBooking(Long customerId, Long bookingId) {
        activeUser(customerId, RoleName.USER);
        return bookings.findOwnedByCustomer(bookingId, customerId).map(this::response)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Booking"));
    }

    @Transactional(readOnly = true)
    public BookingResponse providerBooking(Long providerUserId, Long bookingId) {
        activeUser(providerUserId, RoleName.SERVICE_PROVIDER);
        return bookings.findOwnedByProvider(bookingId, providerUserId).map(this::response)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Booking"));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public BookingResponse adminBooking(Long adminId, Long bookingId) {
        activeUser(adminId, RoleName.ADMIN);
        return bookings.findById(bookingId).map(this::response)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Booking"));
    }

    @Transactional
    public BookingResponse cancelCustomer(Long customerId, Long bookingId, String reason) {
        return cancel(customerId, RoleName.USER, bookingId, reason);
    }

    @Transactional
    public BookingResponse cancelProvider(Long providerUserId, Long bookingId, String reason) {
        return cancel(providerUserId, RoleName.SERVICE_PROVIDER, bookingId, reason);
    }

    private BookingResponse cancel(Long actorId, RoleName role, Long bookingId, String reason) {
        validateReason(reason, "Cancellation");
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Booking"));
        User actor = activeUser(actorId, role);
        assertOwner(booking, actor, role);
        if (!CANCELLABLE_STATUSES.contains(booking.getStatus())) {
            throw new MarketplaceConflictException("This booking cannot be cancelled in its current status.");
        }
        BookingStatus old = booking.getStatus();
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancellationReason(reason.trim());
        booking.setCancelledBy(actor);
        booking.setCancelledAt(now());
        bookings.save(booking);
        appendHistory(booking, old, BookingStatus.CANCELLED, actor, reason.trim());
        publishAfterCommit(booking);
        return response(booking);
    }

    @Transactional
    public BookingResponse accept(Long providerUserId, Long bookingId) {
        Booking booking = lockBooking(bookingId);
        User actor = activeUser(providerUserId, RoleName.SERVICE_PROVIDER);
        assertOwner(booking, actor, RoleName.SERVICE_PROVIDER);
        ProviderProfile provider = providers.findByIdForBookingUpdate(booking.getProvider().getId())
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Provider"));
        ensureEligibleProvider(provider);
        requireStatus(booking, BookingStatus.PENDING);
        if (booking.getBookingDate().isBefore(LocalDate.now(ZoneOffset.UTC))
                || (booking.getBookingDate().equals(LocalDate.now(ZoneOffset.UTC))
                        && !booking.getStartTime().isAfter(LocalTime.now(ZoneOffset.UTC)))) {
            throw new MarketplaceConflictException("The requested booking time has already passed.");
        }
        List<Booking> conflicts = bookings.findOverlappingForUpdate(provider.getId(), booking.getBookingDate(),
                SLOT_BLOCKING_STATUSES, booking.getId(), booking.getStartTime(), booking.getEndTime());
        if (!conflicts.isEmpty()) throw new MarketplaceConflictException("The requested provider time slot is no longer available.");
        return transition(booking, BookingStatus.ACCEPTED, actor, null);
    }

    @Transactional
    public BookingResponse reject(Long providerUserId, Long bookingId, String reason) {
        validateReason(reason, "Rejection");
        Booking booking = lockBooking(bookingId);
        User actor = activeUser(providerUserId, RoleName.SERVICE_PROVIDER);
        assertOwner(booking, actor, RoleName.SERVICE_PROVIDER);
        requireStatus(booking, BookingStatus.PENDING);
        booking.setRejectionReason(reason.trim());
        booking.setRejectedAt(now());
        return transition(booking, BookingStatus.REJECTED, actor, reason.trim());
    }

    @Transactional
    public BookingResponse confirm(Long providerUserId, Long bookingId) {
        return providerTransition(providerUserId, bookingId, BookingStatus.ACCEPTED, BookingStatus.CONFIRMED, null);
    }

    @Transactional
    public BookingResponse start(Long providerUserId, Long bookingId) {
        return providerTransition(providerUserId, bookingId, BookingStatus.CONFIRMED, BookingStatus.IN_PROGRESS, null);
    }

    @Transactional
    public BookingResponse complete(Long providerUserId, Long bookingId) {
        BookingResponse result = providerTransition(providerUserId, bookingId, BookingStatus.IN_PROGRESS, BookingStatus.COMPLETED, null);
        return result;
    }

    private BookingResponse providerTransition(Long providerUserId, Long bookingId, BookingStatus expected,
            BookingStatus target, String reason) {
        Booking booking = lockBooking(bookingId);
        User actor = activeUser(providerUserId, RoleName.SERVICE_PROVIDER);
        assertOwner(booking, actor, RoleName.SERVICE_PROVIDER);
        requireStatus(booking, expected);
        if (target == BookingStatus.IN_PROGRESS) booking.setStartedAt(now());
        if (target == BookingStatus.COMPLETED) booking.setCompletedAt(now());
        return transition(booking, target, actor, reason);
    }

    private BookingResponse transition(Booking booking, BookingStatus target, User actor, String reason) {
        BookingStatus previous = booking.getStatus();
        booking.setStatus(target);
        if (target == BookingStatus.ACCEPTED) booking.setAcceptedAt(now());
        if (target == BookingStatus.CONFIRMED) booking.setConfirmedAt(now());
        bookings.saveAndFlush(booking);
        appendHistory(booking, previous, target, actor, reason);
        publishAfterCommit(booking);
        return response(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingStatusHistoryResponse> history(Long bookingId, Long actorId, RoleName role) {
        if (role == RoleName.ADMIN) {
            activeUser(actorId, RoleName.ADMIN);
            if (!bookings.existsById(bookingId)) throw new MarketplaceResourceNotFoundException("Booking");
        } else if (role == RoleName.USER) {
            activeUser(actorId, RoleName.USER);
            if (bookings.findOwnedByCustomer(bookingId, actorId).isEmpty()) throw new MarketplaceResourceNotFoundException("Booking");
        } else {
            activeUser(actorId, RoleName.SERVICE_PROVIDER);
            if (bookings.findOwnedByProvider(bookingId, actorId).isEmpty()) throw new MarketplaceResourceNotFoundException("Booking");
        }
        return history.findAllByBookingIdOrderByChangedAtAscIdAsc(bookingId).stream()
                .map(item -> new BookingStatusHistoryResponse(item.getId(), item.getPreviousStatus(), item.getNewStatus(),
                        item.getChangedBy().getId(), item.getChangedByRole(), item.getReason(), item.getChangedAt())).toList();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public BookingStatisticsResponse statistics(Long adminId) {
        activeUser(adminId, RoleName.ADMIN);
        Map<BookingStatus, Long> counts = new EnumMap<>(BookingStatus.class);
        for (BookingStatus status : BookingStatus.values()) counts.put(status, 0L);
        bookings.countGroupedByStatus().forEach(row -> counts.put(row.getStatus(), row.getTotal()));
        return new BookingStatisticsResponse(counts.values().stream().mapToLong(Long::longValue).sum(), counts);
    }

    private Booking lockBooking(Long id) {
        return bookings.findByIdForUpdate(id).orElseThrow(() -> new MarketplaceResourceNotFoundException("Booking"));
    }

    private User activeUser(Long id, RoleName role) {
        return users.findById(id).filter(user -> Boolean.TRUE.equals(user.getIsActive())
                && user.getRole() != null && user.getRole().getName() == role)
                .orElseThrow(() -> new AccessDeniedException("Active account with required role is required."));
    }

    private void ensureEligibleProvider(ProviderProfile provider) {
        if (!Boolean.TRUE.equals(provider.getUser().getIsActive()) || provider.getSuspendedAt() != null
                || provider.getApprovalStatus() != ProviderApprovalStatus.APPROVED) {
            throw new MarketplaceConflictException("Only active, approved providers may accept bookings.");
        }
    }

    private void assertOwner(Booking booking, User actor, RoleName role) {
        boolean owner = role == RoleName.USER
                ? booking.getCustomer().getId().equals(actor.getId())
                : role == RoleName.SERVICE_PROVIDER && booking.getProvider().getUser().getId().equals(actor.getId());
        if (!owner) throw new MarketplaceResourceNotFoundException("Booking");
    }

    private void requireStatus(Booking booking, BookingStatus expected) {
        if (booking.getStatus() != expected) throw new MarketplaceConflictException("Booking must be " + expected + " to perform this action.");
    }

    private void appendHistory(Booking booking, BookingStatus previous, BookingStatus next, User actor, String reason) {
        BookingStatusHistory entry = new BookingStatusHistory();
        entry.setBooking(booking);
        entry.setPreviousStatus(previous);
        entry.setNewStatus(next);
        entry.setChangedBy(actor);
        entry.setChangedByRole(actor.getRole().getName());
        entry.setReason(reason);
        history.save(entry);
    }

    private void publishAfterCommit(Booking booking) {
        BookingDomainEvent event = new BookingDomainEvent(booking.getId(), booking.getBookingReference(),
                booking.getCustomer().getId(), booking.getProvider().getUser().getId(), booking.getStatus(), now());
        Runnable publish = () -> {
            try {
                events.publishEvent(event);
            } catch (RuntimeException exception) {
                LOGGER.warn("Booking event publication failed for booking {}", booking.getId(), exception);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish.run();
                }
            });
        } else {
            publish.run();
        }
    }

    private void validateReason(String reason, String label) {
        if (reason == null || reason.trim().length() < 10 || reason.trim().length() > 500) {
            throw new IllegalArgumentException(label + " reason must be between 10 and 500 characters.");
        }
    }

    private BookingResponse response(Booking booking) {
        ProviderService service = booking.getProviderService();
        String category = service.getCategory() == null ? service.getServiceCategory() : service.getCategory().getName();
        return new BookingResponse(booking.getId(), booking.getBookingReference(), booking.getCustomer().getId(),
                booking.getCustomer().getFullName(), booking.getProvider().getId(), booking.getProvider().getUser().getFullName(),
                service.getId(), service.getServiceName() == null ? service.getSpecificServicesOffered() : service.getServiceName(),
                category, booking.getBookingDate(), booking.getStartTime(), booking.getEndTime(), booking.getServiceAddress(),
                booking.getCustomerNotes(), booking.getAdditionalRequirements(), booking.getBookingPrice(), booking.getPricingType(),
                booking.getStatus(), booking.getRejectionReason(), booking.getCancellationReason(), booking.getCreatedAt(),
                booking.getAcceptedAt(), booking.getConfirmedAt(), booking.getRejectedAt(), booking.getStartedAt(), booking.getCompletedAt(),
                booking.getCancelledAt(), booking.getVersion());
    }

    private PageRequest pageRequest(int page, int size, String sortBy, String direction) {
        if (page < 0 || size < 1) throw new IllegalArgumentException("Page must be non-negative and size positive.");
        List<String> allowed = List.of("createdAt", "bookingDate", "status", "id");
        String sort = sortBy == null ? "createdAt" : sortBy;
        if (!allowed.contains(sort)) throw new IllegalArgumentException("Unsupported sort field.");
        return PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.fromString(direction == null ? "DESC" : direction), sort));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
