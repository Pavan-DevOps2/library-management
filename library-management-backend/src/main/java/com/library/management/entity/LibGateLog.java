package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "lib_gate_logs", indexes = {
    @Index(name = "idx_lib_gate_member_entry", columnList = "member_id, entry_at"),
    @Index(name = "idx_lib_gate_open", columnList = "exit_at")
})
@Getter
@Setter
public class LibGateLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private LibMember member;

    @Column(name = "entry_at", nullable = false)
    private LocalDateTime entryAt = LocalDateTime.now();

    @Column(name = "exit_at")
    private LocalDateTime exitAt;

    @Column(length = 64)
    private String deviceLabel;
}
