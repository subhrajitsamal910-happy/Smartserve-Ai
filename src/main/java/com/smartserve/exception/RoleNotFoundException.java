package com.smartserve.exception;
public class RoleNotFoundException extends RuntimeException { public RoleNotFoundException(String role) { super("Required role not found: " + role); } }
