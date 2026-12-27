package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "lib_permissions", uniqueConstraints = {
    @UniqueConstraint(name = "uk_lib_permission_code", columnNames = "code")
})
@Getter
@Setter
public class LibPermission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 64)
    private String moduleName;

    @Column(nullable = false)
    private boolean active = true;
}
