package com.smartserve.controller;

import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.MarketplaceServiceResponse;
import com.smartserve.dto.response.PageResponse;
import com.smartserve.dto.response.ServiceCategoryResponse;
import com.smartserve.service.MarketplaceCatalogService;

@RestController
@RequestMapping("/api/customer/services")
@PreAuthorize("hasRole('USER')")
public class CustomerServiceDiscoveryController {
    private final MarketplaceCatalogService catalog;

    public CustomerServiceDiscoveryController(MarketplaceCatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/categories")
    public ResponseEntity<ApiResponse<PageResponse<ServiceCategoryResponse>>> categories(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "name") String sortBy, @RequestParam(defaultValue = "ASC") String direction) {
        return ResponseEntity.ok(ApiResponse.success("Active service categories retrieved.",
                PageResponse.from(catalog.categories(page, size, query, true, sortBy, direction))));
    }

    @GetMapping("/categories/{categoryId}/services")
    public ResponseEntity<ApiResponse<PageResponse<MarketplaceServiceResponse>>> byCategory(@PathVariable Long categoryId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy, @RequestParam(defaultValue = "DESC") String direction) {
        return ResponseEntity.ok(ApiResponse.success("Category services retrieved.",
                PageResponse.from(catalog.discoverByCategory(categoryId, page, size, sortBy, direction))));
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<PageResponse<MarketplaceServiceResponse>>> search(
            @RequestParam(required = false) String query, @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) BigDecimal minPrice, @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String location, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String direction) {
        return ResponseEntity.ok(ApiResponse.success("Services retrieved.", PageResponse.from(
                catalog.discover(categoryId, query, minPrice, maxPrice, location, page, size, sortBy, direction))));
    }

    @GetMapping("/{serviceId}")
    public ResponseEntity<ApiResponse<MarketplaceServiceResponse>> get(@PathVariable Long serviceId) {
        return ResponseEntity.ok(ApiResponse.success("Service retrieved.", catalog.discoverById(serviceId)));
    }
}
