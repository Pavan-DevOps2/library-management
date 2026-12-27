package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "lib_sequences")
@Getter
@Setter
public class LibSequence {
    @Id
    @Column(length = 64)
    private String seqKey;

    @Column(nullable = false)
    private long nextValue = 1L;
}
