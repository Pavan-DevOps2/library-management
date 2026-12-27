package com.library.management.security;

import com.library.management.entity.LibPermission;
import com.library.management.entity.LibUser;
import com.library.management.repository.LibUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final LibUserRepository userRepository;
    private final AuthPrincipalCache principalCache;

    public JwtAuthenticationFilter(
        JwtService jwtService,
        LibUserRepository userRepository,
        AuthPrincipalCache principalCache
    ) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.principalCache = principalCache != null ? principalCache : new AuthPrincipalCache();
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            AuthenticatedLibraryPrincipal parsed = jwtService.parseAndValidate(token);
            if (parsed != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                AuthenticatedLibraryPrincipal livePrincipal = resolveLivePrincipal(parsed);
                if (livePrincipal != null) {
                    List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                    authorities.add(new SimpleGrantedAuthority("ROLE_" + livePrincipal.roleCode()));
                    for (String perm : livePrincipal.permissions()) {
                        authorities.add(new SimpleGrantedAuthority(perm));
                    }
                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                        livePrincipal, null, authorities
                    );
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            }
        }
        filterChain.doFilter(request, response);
    }

    private AuthenticatedLibraryPrincipal resolveLivePrincipal(AuthenticatedLibraryPrincipal parsed) {
        AuthPrincipalCache.Entry cached = principalCache.get(parsed.userId());
        if (cached != null) {
            if (!cached.allowed() || cached.principal().tokenVersion() != parsed.tokenVersion()) {
                return null;
            }
            return cached.principal();
        }
        LibUser user = userRepository.findById(parsed.userId()).orElse(null);
        if (user != null && user.isActive() && !user.isLocked()
            && user.getRole() != null && user.getRole().isActive()) {
            List<String> perms = user.getRole().getPermissions().stream()
                .filter(LibPermission::isActive)
                .map(LibPermission::getCode)
                .sorted()
                .toList();
            AuthenticatedLibraryPrincipal livePrincipal = new AuthenticatedLibraryPrincipal(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole().getCode(),
                user.getRole().getName(),
                perms,
                user.getTokenVersion()
            );
            principalCache.putAllowed(user.getId(), livePrincipal);
            return livePrincipal.tokenVersion() == parsed.tokenVersion() ? livePrincipal : null;
        }
        principalCache.putDenied(parsed.userId());
        return null;
    }
}
