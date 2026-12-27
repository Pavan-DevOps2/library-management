package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(
    name = "lib_members",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_lib_member_code", columnNames = "member_code"),
        @UniqueConstraint(name = "uk_lib_member_barcode", columnNames = "barcode")
    },
    indexes = {
        @Index(name = "idx_lib_member_batch_status", columnList = "batch_year, status"),
        @Index(name = "idx_lib_member_user", columnList = "user_id")
    }
)
@Getter
@Setter
public class LibMember {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_code", nullable = false, length = 48)
    private String memberCode;

    @Column(nullable = false, length = 64)
    private String barcode;

    @Column(nullable = false, length = 160)
    private String fullName;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private LibMemberCategory category;

    @Column(length = 100)
    private String department;

    @Column(name = "batch_year", length = 24)
    private String batchYear;

    @Column(length = 32)
    private String semesterOrYear;

    @Column(length = 24)
    private String mobile;

    @Column(length = 160)
    private String email;

    @Column(nullable = false, length = 24)
    private String status = "ACTIVE"; // ACTIVE | SUSPENDED | GRADUATED | LEFT

    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id")
    private LibUser user;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
