package com.smartserve.security;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public class SmartServeUserDetails implements UserDetails {
    private final Long id;
    private final String email;
    private final String password;
    private final String role;
    private final boolean active;
    private final Long sessionId;

    public SmartServeUserDetails(Long id, String email, String password, String role, boolean active, Long sessionId) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.role = role;
        this.active = active;
        this.sessionId = sessionId;
    }

    public Long getId() { return id; }
    public String getRole() { return role; }
    public Long getSessionId() { return sessionId; }
    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }
    @Override public String getPassword() { return password; }
    @Override public String getUsername() { return email; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return active; }
}
