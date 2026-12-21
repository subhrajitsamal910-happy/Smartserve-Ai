package com.smartserve.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.request.ProviderServiceRequest;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.MarketplaceServiceResponse;
import com.smartserve.dto.response.PageResponse;
import com.smartserve.security.SmartServeUserDetails;
import com.smartserve.service.MarketplaceCatalogService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/provider/services")
@PreAuthorize("hasRole('SERVICE_PROVIDER')")
public class ProviderServiceController {
    private final MarketplaceCatalogService catalog;

    public ProviderServiceController(MarketplaceCatalogService catalog) {
        this.catalog = catalog;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<MarketplaceServiceResponse>> create(Authentication auth,
            @Valid @RequestBody ProviderServiceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Service created.",
                catalog.createService(userId(auth), request)));
    }

    @PutMapping("/{serviceId}")
    public ResponseEntity<ApiResponse<MarketplaceServiceResponse>> update(Authentication auth,
            @PathVariable Long serviceId, @Valid @RequestBody ProviderServiceRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Service updated.",
                catalog.updateService(userId(auth), serviceId, request)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<MarketplaceServiceResponse>>> list(Authentication auth,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Boolean active, @RequestParam(required = false) Long categoryId,
            @RequestParam(defaultValue = "createdAt") String sortBy, @RequestParam(defaultValue = "DESC") String direction) {
        Page<MarketplaceServiceResponse> result = catalog.ownServices(userId(auth), page, size, active, categoryId, sortBy, direction);
        return ResponseEntity.ok(ApiResponse.success("Provider services retrieved.", PageResponse.from(result)));
    }

    @GetMapping("/{serviceId}")
    public ResponseEntity<ApiResponse<MarketplaceServiceResponse>> get(Authentication auth, @PathVariable Long serviceId) {
        return ResponseEntity.ok(ApiResponse.success("Provider service retrieved.", catalog.ownService(userId(auth), serviceId)));
    }

    @PatchMapping("/{serviceId}/activate")
    public ResponseEntity<ApiResponse<MarketplaceServiceResponse>> activate(Authentication auth, @PathVariable Long serviceId) {
        return ResponseEntity.ok(ApiResponse.success("Provider service activated.", catalog.setServiceActive(userId(auth), serviceId, true)));
    }

    @PatchMapping("/{serviceId}/deactivate")
    public ResponseEntity<ApiResponse<MarketplaceServiceResponse>> deactivate(Authentication auth, @PathVariable Long serviceId) {
        return ResponseEntity.ok(ApiResponse.success("Provider service deactivated.", catalog.setServiceActive(userId(auth), serviceId, false)));
    }

    private Long userId(Authentication auth) {
        return ((SmartServeUserDetails) auth.getPrincipal()).getId();
    }
}
