package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Photo attached to a report. The file lives on local disk and is served from /uploads/**. */
@Entity
@Table(name = "report_photo", indexes = @Index(name = "idx_photo_report", columnList = "report_id"))
@Getter
@Setter
@NoArgsConstructor
public class ReportPhoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private Report report;

    @Column(nullable = false, length = 120)
    private String fileName;

    @Column(nullable = false, length = 300)
    private String url;

    @Column(length = 60)
    private String contentType;

    private long sizeBytes;

    @Column(nullable = false)
    private Instant uploadedAt = Instant.now();
}
