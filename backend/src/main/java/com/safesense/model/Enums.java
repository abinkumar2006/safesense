package com.safesense.model;

/**
 * Small enums grouped in one place. They are nested, so refer to them as e.g. {@code Enums.LightStatus}.
 */
public final class Enums {

    private Enums() { }

    public enum LightStatus { WORKING, FAULTY }

    public enum FacilityType { POLICE, HOSPITAL, FIRE }

    /** Land-use context of a crowd/activity zone. */
    public enum AreaType { COMMERCIAL, TRANSIT, RESIDENTIAL, PARK, INDUSTRIAL, ISOLATED }

    public enum IssueStatus { OPEN, RESOLVED }

    public enum SosStatus { ACTIVE, RESOLVED }

    public enum SosTrigger { MANUAL, VOICE, SLEEP_NO_RESPONSE, ROUTE_DEVIATION }

    public enum NotificationType { SOS_ALERT, SOS_RESOLVED, LIVE_SHARE, REPORT_STATUS, NEW_REPORT, SLEEP_CHECK, JOURNEY, SYSTEM }

    public enum CorridorStatus { DETECTED, ASSIGNED, IN_PROGRESS, RESOLVED }

    public enum JourneyStatus { ACTIVE, COMPLETED, ALERTED, CANCELLED }

    public enum SharePurpose { SHARE, SOS, JOURNEY }
}
