package com.safesense.engine;

import com.safesense.model.Enums.AreaType;

/**
 * Model input: the raw signals for one location at one hour. Produced by {@link FeatureExtractor}
 * from stored data, consumed by {@link SafetyEngine}. Keeping this as a plain feature vector means a
 * trained model could later replace the rule-based engine without touching data access.
 *
 * @param hour               hour of day 0-23 (local time)
 * @param areaType           land use of the containing zone (null = unknown)
 * @param nearMainRoad       zone sits on a main road
 * @param activityLevel      crowd activity 0-100 at this hour (null = unknown)
 * @param workingLights      working streetlights within the lighting radius
 * @param faultyLights       faulty streetlights within the lighting radius
 * @param incidentDensity    recency-, severity- and distance-weighted incident sum
 * @param incidentCount      incidents within the incident radius (any age)
 * @param infraSeverity      summed severity of open infrastructure issues nearby
 * @param openInfraCount     number of open infrastructure issues nearby
 * @param policeDistanceM    distance to the nearest police station (null = none known)
 * @param hospitalDistanceM  distance to the nearest hospital
 * @param fireDistanceM      distance to the nearest fire station
 * @param communityWeight    weighted sum of open community reports nearby
 * @param openReportCount    open community reports nearby
 * @param verifiedReportCount open reports nearby that authorities have verified
 */
public record SafetyFeatures(
        int hour,
        AreaType areaType,
        boolean nearMainRoad,
        Integer activityLevel,
        int workingLights,
        int faultyLights,
        double incidentDensity,
        int incidentCount,
        double infraSeverity,
        int openInfraCount,
        Double policeDistanceM,
        Double hospitalDistanceM,
        Double fireDistanceM,
        double communityWeight,
        int openReportCount,
        int verifiedReportCount
) {
    /** Copy with a different hour (used for "what-if" time slider queries in tests). */
    public SafetyFeatures atHour(int newHour) {
        return new SafetyFeatures(newHour, areaType, nearMainRoad, activityLevel, workingLights, faultyLights,
                incidentDensity, incidentCount, infraSeverity, openInfraCount, policeDistanceM, hospitalDistanceM,
                fireDistanceM, communityWeight, openReportCount, verifiedReportCount);
    }
}
