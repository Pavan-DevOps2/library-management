package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "lib_reservations", indexes = {
    @Index(name = "idx_lib_res_title_status", columnList = "title_id, status, requested_at"),
    @Index(name = "idx_lib_res_member_status", columnList = "member_id, status")
})
@Getter
@Setter
public class LibReservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "title_id", nullable = false)
    private LibBookTitle title;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private LibMember member;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt = LocalDateTime.now();

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "allocated_copy_id")
    private LibBookCopy allocatedCopy;

    private LocalDateTime holdExpiresAt;

    @Column(nullable = false, length = 24)
    private String status = "QUEUED"; // QUEUED | READY | FULFILLED | EXPIRED | CANCELLED
}
