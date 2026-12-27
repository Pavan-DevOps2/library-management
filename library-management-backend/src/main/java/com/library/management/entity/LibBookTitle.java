package com.library.management.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "lib_book_titles", indexes = {
    @Index(name = "idx_lib_title_name", columnList = "title"),
    @Index(name = "idx_lib_title_isbn", columnList = "isbn13"),
    @Index(name = "idx_lib_title_dept", columnList = "department, subject")
})
@Getter
@Setter
public class LibBookTitle {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 32)
    private String isbn13;

    @Column(nullable = false, length = 240)
    private String title;

    @Column(length = 240)
    private String subtitle;

    @Column(nullable = false, length = 240)
    private String authors;

    @Column(length = 160)
    private String publisher;

    @Column(length = 40)
    private String edition;

    private Integer pubYear;

    @Column(length = 40)
    private String language = "English";

    private Integer pages;

    @Column(length = 100)
    private String department;

    @Column(length = 120)
    private String subject;

    @Column(length = 60)
    private String callNumber;

    @Column(nullable = false, length = 32)
    private String category = "TEXTBOOK"; // TEXTBOOK | REFERENCE | JOURNAL | THESIS | QUESTION_BANK

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
