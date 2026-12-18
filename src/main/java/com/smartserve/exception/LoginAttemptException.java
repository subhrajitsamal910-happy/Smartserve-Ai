package com.smartserve.exception;

import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;

public class LoginAttemptException extends RuntimeException {
    private final HttpStatus status;
    private final int remainingAttempts;
    private final boolean locked;
    private final long remainingLockTime;
    private final LocalDateTime lockedUntil;

    public LoginAttemptException(String message, HttpStatus status, int remainingAttempts,
            boolean locked, long remainingLockTime, LocalDateTime lockedUntil) {
        super(message);
        this.status = status;
        this.remainingAttempts = remainingAttempts;
        this.locked = locked;
        this.remainingLockTime = remainingLockTime;
        this.lockedUntil = lockedUntil;
    }

    public HttpStatus getStatus() { return status; }
    public int getRemainingAttempts() { return remainingAttempts; }
    public boolean isLocked() { return locked; }
    public long getRemainingLockTime() { return remainingLockTime; }
    public LocalDateTime getLockedUntil() { return lockedUntil; }
}
