package com.library.management.security;

import java.util.List;

public record AuthenticatedLibraryPrincipal(
    Long userId,
    String username,
    String fullName,
    String roleCode,
    String roleName,
    List<String> permissions,
    long tokenVersion
) {}
