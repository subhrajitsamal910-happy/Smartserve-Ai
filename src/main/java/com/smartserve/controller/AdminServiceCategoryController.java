package com.smartserve.controller;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartserve.dto.request.ServiceCategoryRequest;
import com.smartserve.dto.response.ApiResponse;
import com.smartserve.dto.response.PageResponse;
import com.smartserve.dto.response.ServiceCategoryResponse;
import com.smartserve.service.MarketplaceCatalogService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/service-categories")
@PreAuthorize("hasRole('ADMIN')")
public class AdminServiceCategoryController {
    private final MarketplaceCatalogService catalog;

    public AdminServiceCategoryController(MarketplaceCatalogService catalog) {
        this.catalog = catalog;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ServiceCategoryResponse>> create(@Valid @RequestBody ServiceCategoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Service category created.", catalog.createCategory(request)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ServiceCategoryResponse>> update(@PathVariable Long id,
            @Valid @RequestBody ServiceCategoryRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Service category updated.", catalog.updateCategory(id, request)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<ServiceCategoryResponse>>> list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String query, @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "name") String sortBy, @RequestParam(defaultValue = "ASC") String direction) {
        Page<ServiceCategoryResponse> result = catalog.categories(page, size, query, active, sortBy, direction);
        return ResponseEntity.ok(ApiResponse.success("Service categories retrieved.", PageResponse.from(result)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ServiceCategoryResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Service category retrieved.", catalog.categoryById(id, false)));
    }

    @PatchMapping("/{id}/activate")
    public ResponseEntity<ApiResponse<ServiceCategoryResponse>> activate(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Service category activated.", catalog.setCategoryActive(id, true)));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<ApiResponse<ServiceCategoryResponse>> deactivate(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Service category deactivated.", catalog.setCategoryActive(id, false)));
    }
}
