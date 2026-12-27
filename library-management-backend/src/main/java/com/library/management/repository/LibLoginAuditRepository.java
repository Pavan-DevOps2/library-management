package com.library.management.repository;

import com.library.management.entity.LibLoginAudit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LibLoginAuditRepository extends JpaRepository<LibLoginAudit, Long> {
}
