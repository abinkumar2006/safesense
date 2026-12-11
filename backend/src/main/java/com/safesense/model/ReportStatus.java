package com.safesense.model;

/** Report lifecycle: REPORTED -> VERIFIED -> ASSIGNED -> IN_PROGRESS -> RESOLVED (forward only). */
public enum ReportStatus {
    REPORTED("Reported"),
    VERIFIED("Verified"),
    ASSIGNED("Assigned"),
    IN_PROGRESS("In progress"),
    RESOLVED("Resolved");

    private final String label;

    ReportStatus(String label) { this.label = label; }

    public String getLabel() { return label; }

    public boolean isOpen() { return this != RESOLVED; }

    /** True when moving from this status to {@code next} goes forward in the lifecycle. */
    public boolean canMoveTo(ReportStatus next) {
        return next != null && next.ordinal() > this.ordinal();
    }
}
