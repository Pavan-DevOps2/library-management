package com.library.management.service;

import com.library.management.dto.LibraryDtos.*;
import com.library.management.entity.*;
import com.library.management.repository.*;
import com.library.management.security.AuthPrincipalCache;
import com.library.management.security.AuthenticatedLibraryPrincipal;
import com.library.management.security.JwtService;
import com.library.management.security.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class LibAuthService {
    private static final int MAX_FAILED_ATTEMPTS = 5;

    private final LibUserRepository userRepository;
    private final LibRoleRepository roleRepository;
    private final LibMemberRepository memberRepository;
    private final LibLoginAuditRepository auditRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Autowired(required = false)
    private AuthPrincipalCache principalCache;

    public LibAuthService(
        LibUserRepository userRepository,
        LibRoleRepository roleRepository,
        LibMemberRepository memberRepository,
        LibLoginAuditRepository auditRepository,
        PasswordEncoder passwordEncoder,
        JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.memberRepository = memberRepository;
        this.auditRepository = auditRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public LoginResponse login(LoginRequest request, String ipAddress, String userAgent) {
        String username = request.username().trim();
        LibUser user = userRepository.findByUsernameIgnoreCase(username).orElse(null);
        if (user == null) {
            recordAudit(username, null, "BAD_CREDENTIALS", ipAddress, userAgent);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        if (!user.isActive() || user.getRole() == null || !user.getRole().isActive()) {
            recordAudit(user.getUsername(), user.getId(), "DISABLED", ipAddress, userAgent);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is inactive. Contact the Librarian.");
        }
        if (user.isLocked()) {
            recordAudit(user.getUsername(), user.getId(), "LOCKED", ipAddress, userAgent);
            throw new ResponseStatusException(HttpStatus.LOCKED, "Account locked due to failed logins. Ask the Librarian to unlock it.");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setLocked(true);
            }
            userRepository.save(user);
            evictCache(user.getId());
            recordAudit(user.getUsername(), user.getId(), user.isLocked() ? "LOCKED_NOW" : "BAD_CREDENTIALS", ipAddress, userAgent);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }

        user.setFailedLoginAttempts(0);
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);
        recordAudit(user.getUsername(), user.getId(), "SUCCESS", ipAddress, userAgent);

        return new LoginResponse(
            jwtService.generateToken(user),
            jwtService.getExpirationMs(),
            toUserInfo(user)
        );
    }

    @Transactional(readOnly = true)
    public UserInfo getCurrentUserInfo() {
        AuthenticatedLibraryPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        LibUser user = userRepository.findById(principal.userId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return toUserInfo(user);
    }

    @Transactional
    public LoginResponse refreshToken() {
        AuthenticatedLibraryPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        LibUser user = userRepository.findById(principal.userId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (!user.isActive() || user.isLocked() || user.getTokenVersion() != principal.tokenVersion()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Session expired");
        }
        return new LoginResponse(jwtService.generateToken(user), jwtService.getExpirationMs(), toUserInfo(user));
    }

    @Transactional
    public void changeMyPassword(ChangePasswordRequest request) {
        AuthenticatedLibraryPrincipal principal = SecurityUtils.getCurrentPrincipal();
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        LibUser user = userRepository.findById(principal.userId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        if (request.newPassword().trim().length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New password must be at least 6 characters");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword().trim()));
        user.setPasswordChangeRequired(false);
        user.setTokenVersion(user.getTokenVersion() + 1L);
        userRepository.save(user);
        evictCache(user.getId());
    }

    @Transactional
    public UserInfo createStaffUser(UserCreateRequest request) {
        String username = request.username().trim();
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists: " + username);
        }
        if (request.password().trim().length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters");
        }
        LibRole role = roleRepository.findByCode(request.roleCode().trim().toUpperCase())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown role: " + request.roleCode()));

        LibUser user = new LibUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password().trim()));
        user.setFullName(request.fullName().trim());
        user.setEmail(trimToNull(request.email()));
        user.setRole(role);
        user.setActive(true);
        user.setPasswordChangeRequired(true);
        return toUserInfo(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserInfo> listUsers(String q, String roleCode, Boolean active, int page, int size) {
        PageRequest pageable = PageRequest.of(
            Math.max(0, page),
            Math.max(1, Math.min(size, 100)),
            Sort.by(Sort.Direction.ASC, "username")
        );
        Page<LibUser> users = userRepository.search(trimToNull(q), trimToNull(roleCode), active, pageable);
        return PageResponse.from(users, this::toUserInfo);
    }

    @Transactional
    public UserInfo unlockUser(Long userId) {
        LibUser user = userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setLocked(false);
        user.setFailedLoginAttempts(0);
        userRepository.save(user);
        evictCache(userId);
        return toUserInfo(user);
    }

    @Transactional
    public UserInfo resetUserPassword(Long userId, ResetPasswordRequest request) {
        if (request.newPassword().trim().length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters");
        }
        LibUser user = userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setPasswordHash(passwordEncoder.encode(request.newPassword().trim()));
        user.setLocked(false);
        user.setFailedLoginAttempts(0);
        user.setPasswordChangeRequired(true);
        user.setTokenVersion(user.getTokenVersion() + 1L);
        userRepository.save(user);
        evictCache(userId);
        return toUserInfo(user);
    }

    @Transactional
    public UserInfo toggleActive(Long userId, boolean active) {
        LibUser user = userRepository.findById(userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setActive(active);
        user.setTokenVersion(user.getTokenVersion() + 1L);
        userRepository.save(user);
        evictCache(userId);
        return toUserInfo(user);
    }

    public UserInfo toUserInfo(LibUser user) {
        List<String> perms = user.getRole() == null ? List.of() :
            user.getRole().getPermissions().stream()
                .filter(LibPermission::isActive)
                .map(LibPermission::getCode)
                .sorted()
                .toList();
        LibMember member = memberRepository.findByUserId(user.getId()).orElse(null);
        return new UserInfo(
            user.getId(),
            user.getUsername(),
            user.getFullName(),
            user.getEmail(),
            user.getRole() != null ? user.getRole().getCode() : "",
            user.getRole() != null ? user.getRole().getName() : "",
            perms,
            user.isActive(),
            user.isLocked(),
            user.isPasswordChangeRequired(),
            member != null ? member.getId() : null,
            member != null ? member.getMemberCode() : null
        );
    }

    private void recordAudit(String username, Long userId, String outcome, String ip, String ua) {
        LibLoginAudit audit = new LibLoginAudit();
        audit.setUsername(username);
        audit.setUserId(userId);
        audit.setOutcome(outcome);
        audit.setIpAddress(ip != null && ip.length() > 64 ? ip.substring(0, 64) : ip);
        audit.setUserAgent(ua != null && ua.length() > 255 ? ua.substring(0, 255) : ua);
        auditRepository.save(audit);
    }

    private void evictCache(Long userId) {
        if (principalCache != null && userId != null) {
            principalCache.evict(userId);
        }
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
