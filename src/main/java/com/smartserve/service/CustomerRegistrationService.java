package com.smartserve.service;

import com.smartserve.dto.request.CustomerRegisterRequest;
import com.smartserve.dto.response.CustomerRegisterResponse;

public interface CustomerRegistrationService {
    CustomerRegisterResponse register(CustomerRegisterRequest request);
}
