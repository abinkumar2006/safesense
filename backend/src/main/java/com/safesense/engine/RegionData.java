package com.safesense.engine;

import com.safesense.model.CrowdActivityZone;
import com.safesense.model.EmergencyFacility;
import com.safesense.model.IncidentRecord;
import com.safesense.model.InfrastructureIssue;
import com.safesense.model.Report;
import com.safesense.model.Streetlight;

import java.util.List;

/**
 * Everything the engine needs for an area, loaded once (bounding-box queries) so that many points -
 * a whole route or a heat-map grid - can be scored in memory.
 */
public record RegionData(
        List<Streetlight> lights,
        List<IncidentRecord> incidents,
        List<InfrastructureIssue> issues,
        List<Report> reports,
        List<EmergencyFacility> facilities,
        List<CrowdActivityZone> zones
) { }
