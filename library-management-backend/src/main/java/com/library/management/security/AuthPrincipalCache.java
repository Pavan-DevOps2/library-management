package com.library.management.security;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public class AuthPrincipalCache {
    private static final long DEFAULT_TTL_MS = 60_000L;

    public record Entry(
        AuthenticatedLibraryPrincipal principal,
        boolean allowed,
        long expiresAtMs
    ) {}

    private final ConcurrentHashMap<Long, Entry> cache = new ConcurrentHashMap<>();
    private final long ttlMs;

    public AuthPrincipalCache() {
        this(DEFAULT_TTL_MS);
    }

    public AuthPrincipalCache(long ttlMs) {
        this.ttlMs = ttlMs;
    }

    public Entry get(Long userId) {
        if (userId == null) return null;
        Entry entry = cache.get(userId);
        if (entry == null) return null;
        if (System.currentTimeMillis() > entry.expiresAtMs()) {
            cache.remove(userId, entry);
            return null;
        }
        return entry;
    }

    public void putAllowed(Long userId, AuthenticatedLibraryPrincipal principal) {
        if (userId == null || principal == null) return;
        cache.put(userId, new Entry(principal, true, System.currentTimeMillis() + ttlMs));
    }

    public void putDenied(Long userId) {
        if (userId == null) return;
        cache.put(userId, new Entry(
            new AuthenticatedLibraryPrincipal(userId, "", "", "", "", List.of(), -1L),
            false,
            System.currentTimeMillis() + 15_000L
        ));
    }

    public void evict(Long userId) {
        if (userId != null) {
            cache.remove(userId);
        }
    }

    public void evictAll() {
        cache.clear();
    }
}
