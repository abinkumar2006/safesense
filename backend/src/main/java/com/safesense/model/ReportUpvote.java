package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A community "me too" on a report. One per user per report. */
@Entity
@Table(name = "report_upvote",
        uniqueConstraints = @UniqueConstraint(name = "uk_upvote_report_user", columnNames = {"report_id", "user_id"}),
        indexes = @Index(name = "idx_upvote_report", columnList = "report_id"))
@Getter
@Setter
@NoArgsConstructor
public class ReportUpvote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private Report report;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public ReportUpvote(Report report, User user) {
        this.report = report;
        this.user = user;
    }
}
