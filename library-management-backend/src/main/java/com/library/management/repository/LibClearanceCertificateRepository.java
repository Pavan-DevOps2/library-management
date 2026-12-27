package com.library.management.repository;

import com.library.management.entity.LibClearanceCertificate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LibClearanceCertificateRepository extends JpaRepository<LibClearanceCertificate, Long> {
    List<LibClearanceCertificate> findByMemberIdOrderByIssuedAtDesc(Long memberId);
}
