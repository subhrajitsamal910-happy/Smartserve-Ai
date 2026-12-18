package com.smartserve.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.smartserve.entity.CustomerProfile;

public interface CustomerProfileRepository extends JpaRepository<CustomerProfile, Long> {}
