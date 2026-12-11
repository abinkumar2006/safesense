package com.safesense.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** A community report (Report -> Verify -> Track -> Resolve). */
@Entity
@Table(name = "report", indexes = {
        @Index(name = "idx_report_latlng", columnList = "lat,lng"),
        @Index(name = "idx_report_status", columnList = "status"),
        @Index(name = "idx_report_created", columnList = "created_at"),
        @Index(name = "idx_report_reporter", columnList = "reporter_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ReportCategory category;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(name = "lat", nullable = false)
    private double lat;

    @Column(name = "lng", nullable = false)
    private double lng;

    @Column(length = 120)
    private String areaName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReportStatus status = ReportStatus.REPORTED;

    /** 1-5 severity (category base, raised for night-time risk). */
    private int severity;

    /** Ranking value for the government issue queue (higher = more urgent). */
    private double priorityScore;

    /** Engine score at this spot at 22:00, captured when the report was filed. */
    private int nightScore;

    private int upvoteCount;

    @Column(length = 120)
    private String assignedTo;

    @Column(length = 1000)
    private String resolutionNote;

    /** High-risk corridor this report belongs to, if any. */
    private Long corridorId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    private Instant updatedAt = Instant.now();

    private Instant resolvedAt;

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC")
    private List<ReportStatusHistory> history = new ArrayList<>();

    @OneToMany(mappedBy = "report", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("uploadedAt ASC")
    private List<ReportPhoto> photos = new ArrayList<>();

    public void addHistory(ReportStatus status, String note, User actor, Instant at) {
        ReportStatusHistory h = new ReportStatusHistory();
        h.setReport(this);
        h.setStatus(status);
        h.setNote(note);
        h.setActorId(actor != null ? actor.getId() : null);
        h.setActorName(actor != null ? actor.getFullName() : "System");
        h.setChangedAt(at != null ? at : Instant.now());
        history.add(h);
    }
}
