package com.smartserve.entity;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Index;
import jakarta.persistence.Version;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "provider_services", indexes = {
        @Index(name = "idx_provider_service_provider_active", columnList = "provider_profile_id, active"),
        @Index(name = "idx_provider_service_category_active", columnList = "category_id, active")
})
@Getter
@Setter
@NoArgsConstructor
public class ProviderService {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_profile_id", nullable = false)
    private ProviderProfile providerProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private ServiceCategory category;

    @Column(length = 150)
    private String serviceName;

    @Column(nullable = false, length = 150) private String serviceCategory;
    @Column(nullable = false, length = 500) private String specificServicesOffered;
    @Column(nullable = false, length = 1000) private String serviceDescription;
    @Column(nullable = false, length = 200) private String serviceLocation;
    @Column(nullable = false, length = 200) private String serviceCoverageArea;
    @Column(nullable = false, precision = 12, scale = 2) private BigDecimal startingPrice;
    @Column(nullable = false, length = 100) private String workingDays;
    @Column(nullable = false, length = 100) private String workingHours;
    @Column(nullable = false) private Boolean homeServiceAvailable;

    @Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(length = 24)
    private PricingType pricingType = PricingType.STARTING_FROM;

    private Integer estimatedDurationMinutes;

    @Column
    private Boolean active = true;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    @Column
    private LocalDateTime updatedAt;

    @Version
    private Long version;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
        if (serviceName == null) serviceName = specificServicesOffered;
        if (pricingType == null) pricingType = PricingType.STARTING_FROM;
        if (active == null) active = true;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now(ZoneOffset.UTC);
    }
}
