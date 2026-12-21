package com.smartserve.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.smartserve.dto.response.ApiResponse;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(OtpRateLimitException.class)
    public ResponseEntity<ApiResponse<Void>> rateLimit(OtpRateLimitException ex) {
        return response(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
    }

    @ExceptionHandler(LoginAttemptException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> loginAttempt(LoginAttemptException ex) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("remainingAttempts", ex.getRemainingAttempts());
        details.put("locked", ex.isLocked());
        if (ex.isLocked()) {
            details.put("remainingLockTime", ex.getRemainingLockTime());
            details.put("lockedUntil", ex.getLockedUntil().toString());
        }
        return ResponseEntity.status(ex.getStatus())
                .body(new ApiResponse<>(false, ex.getMessage(), details));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> authentication(AuthenticationException ex) {
        return response(HttpStatus.UNAUTHORIZED, "Invalid email/password or token.");
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<ApiResponse<Void>> duplicate(DuplicateEmailException ex) {
        return response(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler({EmailNotVerifiedException.class, InvalidRegistrationTokenException.class,
            ExpiredRegistrationTokenException.class, InvalidPasswordResetTokenException.class})
    public ResponseEntity<ApiResponse<Void>> verification(RuntimeException ex) {
        HttpStatus status = ex instanceof EmailNotVerifiedException ? HttpStatus.FORBIDDEN : HttpStatus.BAD_REQUEST;
        return response(status, ex.getMessage());
    }

    @ExceptionHandler({InvalidRegistrationRequestException.class, InvalidPasswordException.class,
            InvalidDocumentException.class, IdentityVerificationException.class, TermsNotAcceptedException.class,
            IllegalArgumentException.class})
    public ResponseEntity<ApiResponse<Void>> badRequest(RuntimeException ex) {
        return response(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(RoleNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> role(RoleNotFoundException ex) {
        return response(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> validation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error ->
                errors.put(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ApiResponse<>(false, "Invalid request.", errors));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> malformedRequest(HttpMessageNotReadableException ex) {
        return response(HttpStatus.BAD_REQUEST, "Request body contains invalid or malformed data.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> invalidParameter(MethodArgumentTypeMismatchException ex) {
        return response(HttpStatus.BAD_REQUEST, "A request parameter has an invalid value.");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> unsupportedMediaType(HttpMediaTypeNotSupportedException ex) {
        return response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Request media type is not supported.");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> upload(MaxUploadSizeExceededException ex) {
        return response(HttpStatus.PAYLOAD_TOO_LARGE, "Uploaded file exceeds the allowed size.");
    }

    @ExceptionHandler(ProfilePhotoTooLargeException.class)
    public ResponseEntity<ApiResponse<Void>> profilePhotoTooLarge(ProfilePhotoTooLargeException ex) {
        return response(HttpStatus.PAYLOAD_TOO_LARGE, ex.getMessage());
    }

    @ExceptionHandler(UnsupportedProfilePhotoException.class)
    public ResponseEntity<ApiResponse<Void>> unsupportedProfilePhoto(UnsupportedProfilePhotoException ex) {
        return response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getMessage());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiResponse<Void>> missingMultipartPart(MissingServletRequestPartException ex) {
        return response(HttpStatus.BAD_REQUEST, "A required multipart file or form part is missing.");
    }

    @ExceptionHandler(CustomerProfileNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> customerProfileNotFound(CustomerProfileNotFoundException ex) {
        return response(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ProfilePhotoNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> profilePhotoNotFound(ProfilePhotoNotFoundException ex) {
        return response(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler({ProviderProfileNotFoundException.class, ProviderDocumentNotFoundException.class})
    public ResponseEntity<ApiResponse<Void>> providerResourceNotFound(RuntimeException ex) {
        return response(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ProviderProfileConflictException.class)
    public ResponseEntity<ApiResponse<Void>> providerConflict(ProviderProfileConflictException ex) {
        return response(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(MarketplaceResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> marketplaceNotFound(MarketplaceResourceNotFoundException ex) {
        return response(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(MarketplaceConflictException.class)
    public ResponseEntity<ApiResponse<Void>> marketplaceConflict(MarketplaceConflictException ex) {
        return response(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler({DataIntegrityViolationException.class, ConcurrencyFailureException.class})
    public ResponseEntity<ApiResponse<Void>> persistenceConflict(RuntimeException ex) {
        LOGGER.info("Request conflicted with persisted state: {}", ex.getClass().getSimpleName());
        return response(HttpStatus.CONFLICT, "The request conflicts with the current resource state.");
    }

    @ExceptionHandler(ProviderFileTooLargeException.class)
    public ResponseEntity<ApiResponse<Void>> providerFileTooLarge(ProviderFileTooLargeException ex) {
        return response(HttpStatus.PAYLOAD_TOO_LARGE, ex.getMessage());
    }

    @ExceptionHandler(UnsupportedProviderFileException.class)
    public ResponseEntity<ApiResponse<Void>> unsupportedProviderFile(UnsupportedProviderFileException ex) {
        return response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> forbidden(AccessDeniedException ex) {
        return response(HttpStatus.FORBIDDEN, "Access is forbidden.");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> notFound(NoResourceFoundException ex) {
        return response(HttpStatus.NOT_FOUND, "Requested resource was not found.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unexpected(Exception ex) {
        LOGGER.error("Unhandled request failure", ex);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
    }

    private ResponseEntity<ApiResponse<Void>> response(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ApiResponse.failure(message));
    }
}
