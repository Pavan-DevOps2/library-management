package com.library.management.controller;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.service.LibAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
public class LibAuthController {
    private final LibAuthService authService;

    public LibAuthController(LibAuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "service", "library-management");
    }

    @PostMapping("/api/auth/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpReq) {
        String ip = httpReq.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank()) ip = httpReq.getRemoteAddr();
        return authService.login(request, ip, httpReq.getHeader("User-Agent"));
    }

    @GetMapping("/api/auth/me")
    public UserInfo me() {
        return authService.getCurrentUserInfo();
    }

    @PostMapping("/api/auth/refresh")
    public LoginResponse refresh() {
        return authService.refreshToken();
    }

    @PostMapping("/api/auth/change-password")
    public Map<String, String> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changeMyPassword(request);
        return Map.of("message", "Password updated successfully");
    }

    @GetMapping("/api/library/users")
    @PreAuthorize("hasAnyAuthority('LIBRARY_USER_ADMIN', 'LIBRARY_MEMBER_MANAGE')")
    public PageResponse<UserInfo> listUsers(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String roleCode,
        @RequestParam(required = false) Boolean active,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return authService.listUsers(q, roleCode, active, page, size);
    }

    @PostMapping("/api/library/users")
    @PreAuthorize("hasAuthority('LIBRARY_USER_ADMIN')")
    public UserInfo createUser(@Valid @RequestBody UserCreateRequest request) {
        return authService.createStaffUser(request);
    }

    @PostMapping("/api/library/users/{id}/unlock")
    @PreAuthorize("hasAnyAuthority('LIBRARY_USER_ADMIN', 'LIBRARY_MEMBER_MANAGE')")
    public UserInfo unlockUser(@PathVariable Long id) {
        return authService.unlockUser(id);
    }

    @PostMapping("/api/library/users/{id}/reset-password")
    @PreAuthorize("hasAnyAuthority('LIBRARY_USER_ADMIN', 'LIBRARY_MEMBER_MANAGE')")
    public UserInfo resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        return authService.resetUserPassword(id, request);
    }

    @PatchMapping("/api/library/users/{id}/active")
    @PreAuthorize("hasAuthority('LIBRARY_USER_ADMIN')")
    public UserInfo toggleActive(@PathVariable Long id, @RequestParam boolean active) {
        return authService.toggleActive(id, active);
    }
}
