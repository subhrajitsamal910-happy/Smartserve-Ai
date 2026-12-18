package com.smartserve.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI smartServeOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart Serve AI REST API")
                        .description("REST APIs for the Smart Serve AI service booking platform. "
                                + "Public endpoints support registration, email OTP verification, login, and token refresh. "
                                + "Use the Authorize button with a JWT access token for protected endpoints.")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Smart Serve AI Development Team")
                                .email("support@smartserve.ai"))
                        .license(new License().name("Private Project License")))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .in(SecurityScheme.In.HEADER)
                                .name("Authorization")
                                .description("Enter the JWT access token. Swagger sends it as: Authorization: Bearer YOUR_JWT_ACCESS_TOKEN.")));
    }
}