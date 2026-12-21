package com.smartserve.service;

import java.util.Locale;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartserve.dto.request.ProviderServiceRequest;
import com.smartserve.dto.request.ServiceCategoryRequest;
import com.smartserve.dto.response.MarketplaceServiceResponse;
import com.smartserve.dto.response.ServiceCategoryResponse;
import com.smartserve.entity.ProviderApprovalStatus;
import com.smartserve.entity.ProviderProfile;
import com.smartserve.entity.ProviderService;
import com.smartserve.entity.RoleName;
import com.smartserve.entity.ServiceCategory;
import com.smartserve.exception.MarketplaceConflictException;
import com.smartserve.exception.MarketplaceResourceNotFoundException;
import com.smartserve.repository.ProviderProfileRepository;
import com.smartserve.repository.ProviderServiceRepository;
import com.smartserve.repository.ServiceCategoryRepository;
import jakarta.persistence.criteria.JoinType;

@Service
public class MarketplaceCatalogService {
    private final ServiceCategoryRepository categories;
    private final ProviderServiceRepository services;
    private final ProviderProfileRepository providers;

    public MarketplaceCatalogService(ServiceCategoryRepository categories, ProviderServiceRepository services,
            ProviderProfileRepository providers) {
        this.categories = categories;
        this.services = services;
        this.providers = providers;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceCategoryResponse createCategory(ServiceCategoryRequest request) {
        ServiceCategory category = new ServiceCategory();
        applyCategory(category, request);
        try {
            return categoryResponse(categories.saveAndFlush(category));
        } catch (DataIntegrityViolationException ex) {
            throw new MarketplaceConflictException("A service category with that name already exists.");
        }
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceCategoryResponse updateCategory(long id, ServiceCategoryRequest request) {
        ServiceCategory category = categories.findByIdForUpdate(id)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Service category"));
        category.setName(request.getName().trim());
        category.setDescription(blankToNull(request.getDescription()));
        category.setImageUrl(blankToNull(request.getImageUrl()));
        try {
            return categoryResponse(categories.saveAndFlush(category));
        } catch (DataIntegrityViolationException ex) {
            throw new MarketplaceConflictException("A service category with that name already exists.");
        }
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public ServiceCategoryResponse setCategoryActive(long id, boolean active) {
        ServiceCategory category = categories.findByIdForUpdate(id)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Service category"));
        category.setActive(active);
        return categoryResponse(category);
    }

    @Transactional(readOnly = true)
    public Page<ServiceCategoryResponse> categories(int page, int size, String query, Boolean active,
            String sortBy, String direction) {
        Specification<ServiceCategory> spec = (root, q, cb) -> cb.conjunction();
        if (active != null) spec = spec.and((root, q, cb) -> cb.equal(root.get("active"), active));
        if (query != null && !query.isBlank()) {
            String term = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, q, cb) -> cb.like(cb.lower(root.get("name")), term));
        }
        return categories.findAll(spec, pageRequest(page, size, sortBy, direction,
                Set.of("name", "createdAt", "updatedAt", "active"))).map(this::categoryResponse);
    }

    @Transactional(readOnly = true)
    public ServiceCategoryResponse categoryById(long id, boolean activeOnly) {
        ServiceCategory category = category(id);
        if (activeOnly && !Boolean.TRUE.equals(category.getActive())) {
            throw new MarketplaceResourceNotFoundException("Service category");
        }
        return categoryResponse(category);
    }

    @Transactional
    public MarketplaceServiceResponse createService(long userId, ProviderServiceRequest request) {
        ProviderProfile provider = eligibleProvider(userId);
        ServiceCategory category = activeCategory(request.getCategoryId());
        ProviderService service = new ProviderService();
        service.setProviderProfile(provider);
        applyService(service, request, category);
        return serviceResponse(services.saveAndFlush(service));
    }

    @Transactional
    public MarketplaceServiceResponse updateService(long userId, long serviceId, ProviderServiceRequest request) {
        ProviderService service = services.findOwnedForUpdate(serviceId, userId)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Provider service"));
        eligibleProvider(userId);
        ServiceCategory category = activeCategory(request.getCategoryId());
        applyService(service, request, category);
        return serviceResponse(service);
    }

    @Transactional(readOnly = true)
    public Page<MarketplaceServiceResponse> ownServices(long userId, int page, int size, Boolean active,
            Long categoryId, String sortBy, String direction) {
        providers.findByUserId(userId).orElseThrow(() -> new MarketplaceResourceNotFoundException("Provider profile"));
        Specification<ProviderService> spec = (root, q, cb) -> cb.equal(root.join("providerProfile").get("user").get("id"), userId);
        if (active != null) spec = spec.and((root, q, cb) -> cb.equal(root.get("active"), active));
        if (categoryId != null) spec = spec.and((root, q, cb) -> cb.equal(root.join("category", JoinType.LEFT).get("id"), categoryId));
        return services.findAll(spec, pageRequest(page, size, sortBy, direction,
                Set.of("serviceName", "startingPrice", "createdAt", "updatedAt", "active"))).map(this::serviceResponse);
    }

    @Transactional(readOnly = true)
    public MarketplaceServiceResponse ownService(long userId, long serviceId) {
        ProviderService service = services.findById(serviceId)
                .filter(s -> s.getProviderProfile().getUser().getId().equals(userId))
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Provider service"));
        return serviceResponse(service);
    }

    @Transactional
    public MarketplaceServiceResponse setServiceActive(long userId, long serviceId, boolean active) {
        ProviderService service = services.findOwnedForUpdate(serviceId, userId)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Provider service"));
        if (active) eligibleProvider(userId);
        if (active && (service.getCategory() == null || !Boolean.TRUE.equals(service.getCategory().getActive()))) {
            throw new MarketplaceConflictException("An inactive category cannot be used for a published service.");
        }
        service.setActive(active);
        return serviceResponse(service);
    }

    @Transactional(readOnly = true)
    public Page<MarketplaceServiceResponse> discover(Long categoryId, String query, java.math.BigDecimal minPrice,
            java.math.BigDecimal maxPrice, String location, int page, int size, String sortBy, String direction) {
        if (minPrice != null && minPrice.signum() < 0 || maxPrice != null && maxPrice.signum() < 0) {
            throw new IllegalArgumentException("Price filters cannot be negative.");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new IllegalArgumentException("Minimum price cannot exceed maximum price.");
        }
        Specification<ProviderService> spec = (root, q, cb) -> cb.and(
                cb.isTrue(root.get("active")),
                cb.isTrue(root.join("category").get("active")),
                cb.equal(root.join("providerProfile").get("approvalStatus"), ProviderApprovalStatus.APPROVED),
                cb.isNull(root.join("providerProfile").get("suspendedAt")),
                cb.isTrue(root.join("providerProfile").get("user").get("isActive")),
                cb.equal(root.join("providerProfile").get("user").get("role").get("name"), RoleName.SERVICE_PROVIDER));
        if (categoryId != null) spec = spec.and((root, q, cb) -> cb.equal(root.join("category").get("id"), categoryId));
        if (query != null && !query.isBlank()) {
            String term = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, q, cb) -> cb.or(cb.like(cb.lower(root.get("serviceName")), term),
                    cb.like(cb.lower(root.get("serviceCategory")), term), cb.like(cb.lower(root.get("serviceDescription")), term),
                    cb.like(cb.lower(root.join("category").get("name")), term),
                    cb.like(cb.lower(root.join("providerProfile").get("user").get("fullName")), term),
                    cb.like(cb.lower(root.get("serviceLocation")), term),
                    cb.like(cb.lower(root.get("serviceCoverageArea")), term),
                    cb.like(cb.lower(root.join("providerProfile").get("city")), term)));
        }
        if (minPrice != null) spec = spec.and((root, q, cb) -> cb.greaterThanOrEqualTo(root.get("startingPrice"), minPrice));
        if (maxPrice != null) spec = spec.and((root, q, cb) -> cb.lessThanOrEqualTo(root.get("startingPrice"), maxPrice));
        if (location != null && !location.isBlank()) {
            String term = "%" + location.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, q, cb) -> cb.or(cb.like(cb.lower(root.get("serviceLocation")), term),
                    cb.like(cb.lower(root.get("serviceCoverageArea")), term),
                    cb.like(cb.lower(root.join("providerProfile").get("city")), term)));
        }
        return services.findAll(spec, pageRequest(page, size, sortBy, direction,
                Set.of("serviceName", "startingPrice", "createdAt", "serviceLocation"))).map(this::serviceResponse);
    }

    @Transactional(readOnly = true)
    public MarketplaceServiceResponse discoverById(long id) {
        return services.findById(id).filter(this::isDiscoverable)
                .map(this::serviceResponse).orElseThrow(() -> new MarketplaceResourceNotFoundException("Service"));
    }

    @Transactional(readOnly = true)
    public Page<MarketplaceServiceResponse> discoverByCategory(long categoryId, int page, int size,
            String sortBy, String direction) {
        ServiceCategory category = category(categoryId);
        if (!Boolean.TRUE.equals(category.getActive())) throw new MarketplaceResourceNotFoundException("Service category");
        return discover(categoryId, null, null, null, null, page, size, sortBy, direction);
    }

    private boolean isDiscoverable(ProviderService service) {
        ProviderProfile provider = service.getProviderProfile();
        return Boolean.TRUE.equals(service.getActive()) && service.getCategory() != null
                && Boolean.TRUE.equals(service.getCategory().getActive())
                && provider.getApprovalStatus() == ProviderApprovalStatus.APPROVED
                && provider.getSuspendedAt() == null && Boolean.TRUE.equals(provider.getUser().getIsActive())
                && provider.getUser().getRole().getName() == RoleName.SERVICE_PROVIDER;
    }

    private ProviderProfile eligibleProvider(long userId) {
        ProviderProfile provider = providers.findByUserId(userId)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Provider profile"));
        if (provider.getUser().getRole() == null || provider.getUser().getRole().getName() != RoleName.SERVICE_PROVIDER
                || !Boolean.TRUE.equals(provider.getUser().getIsActive()) || provider.getSuspendedAt() != null
                || provider.getApprovalStatus() != ProviderApprovalStatus.APPROVED) {
            throw new MarketplaceConflictException("Only active, approved providers may publish services.");
        }
        return provider;
    }

    private ServiceCategory activeCategory(long id) {
        ServiceCategory category = categories.findByIdForUpdate(id)
                .orElseThrow(() -> new MarketplaceResourceNotFoundException("Service category"));
        if (!Boolean.TRUE.equals(category.getActive())) throw new MarketplaceConflictException("Service category is inactive.");
        return category;
    }

    private ServiceCategory category(long id) {
        return categories.findById(id).orElseThrow(() -> new MarketplaceResourceNotFoundException("Service category"));
    }

    private void applyCategory(ServiceCategory category, ServiceCategoryRequest request) {
        String name = request.getName().trim();
        if (categories.findByNormalizedName(name.toLowerCase(Locale.ROOT))
                .filter(existing -> !existing.getId().equals(category.getId())).isPresent()) {
            throw new MarketplaceConflictException("A service category with that name already exists.");
        }
        category.setName(name);
        category.setDescription(blankToNull(request.getDescription()));
        category.setImageUrl(blankToNull(request.getImageUrl()));
        if (category.getActive() == null) category.setActive(true);
    }

    private void applyService(ProviderService service, ProviderServiceRequest request, ServiceCategory category) {
        service.setCategory(category);
        service.setServiceName(request.getServiceName().trim());
        service.setSpecificServicesOffered(request.getServiceName().trim());
        service.setServiceCategory(category.getName());
        service.setServiceDescription(request.getDescription().trim());
        service.setStartingPrice(request.getBasePrice());
        service.setPricingType(request.getPricingType());
        service.setEstimatedDurationMinutes(request.getEstimatedDurationMinutes());
        service.setServiceLocation(request.getServiceLocation().trim());
        service.setServiceCoverageArea(request.getServiceCoverageArea().trim());
        service.setWorkingDays(request.getWorkingDays().trim());
        service.setWorkingHours(request.getWorkingHours().trim());
        service.setHomeServiceAvailable(request.getHomeServiceAvailable());
        if (service.getActive() == null) service.setActive(true);
    }

    private ServiceCategoryResponse categoryResponse(ServiceCategory category) {
        return new ServiceCategoryResponse(category.getId(), category.getName(), category.getDescription(),
                category.getImageUrl(), Boolean.TRUE.equals(category.getActive()), category.getCreatedAt(), category.getUpdatedAt());
    }

    private MarketplaceServiceResponse serviceResponse(ProviderService service) {
        ProviderProfile provider = service.getProviderProfile();
        ServiceCategory category = service.getCategory();
        return new MarketplaceServiceResponse(service.getId(), provider.getId(), provider.getUser().getFullName(),
                category == null ? null : category.getId(), category == null ? service.getServiceCategory() : category.getName(),
                service.getServiceName() == null ? service.getSpecificServicesOffered() : service.getServiceName(),
                service.getServiceDescription(), service.getStartingPrice(), service.getPricingType(),
                service.getEstimatedDurationMinutes(), service.getServiceLocation(), service.getServiceCoverageArea(),
                Boolean.TRUE.equals(service.getActive()), service.getCreatedAt(), service.getUpdatedAt());
    }

    private PageRequest pageRequest(int page, int size, String sortBy, String direction, Set<String> allowed) {
        if (page < 0 || size < 1) throw new IllegalArgumentException("Page must be non-negative and size positive.");
        String sort = sortBy == null ? "createdAt" : sortBy;
        if (!allowed.contains(sort)) throw new IllegalArgumentException("Unsupported sort field.");
        return PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.fromString(direction == null ? "DESC" : direction), sort));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
