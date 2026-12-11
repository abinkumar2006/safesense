package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** Audit trail of a report's status changes (timestamp + actor). */
@Entity
@Table(name = "report_status_history", indexes = @Index(name = "idx_history_report", columnList = "report_id"))
@Getter
@Setter
@NoArgsConstructor
public class ReportStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private Report report;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReportStatus status;

    @Column(length = 1000)
    private String note;

    private Long actorId;

    @Column(length = 120)
    private String actorName;

    @Column(nullable = false)
    private Instant changedAt = Instant.now();
}
