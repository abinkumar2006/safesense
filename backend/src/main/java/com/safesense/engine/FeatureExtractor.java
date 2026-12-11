package com.safesense.engine;

import com.safesense.model.CrowdActivityZone;
import com.safesense.model.EmergencyFacility;
import com.safesense.model.Enums.FacilityType;
import com.safesense.model.Enums.IssueStatus;
import com.safesense.model.Enums.LightStatus;
import com.safesense.model.IncidentRecord;
import com.safesense.model.InfrastructureIssue;
import com.safesense.model.Report;
import com.safesense.model.ReportStatus;
import com.safesense.model.Streetlight;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** Turns stored data around a point into the {@link SafetyFeatures} vector the engine scores. */
@Component
public class FeatureExtractor {

    private final SafetyEngineProperties.Radii radii;

    public FeatureExtractor(SafetyEngineProperties props) {
        SafetyEngineProperties p = props == null ? SafetyEngineProperties.defaults() : props.withDefaults();
        this.radii = p.radii();
    }

    public SafetyFeatures extract(RegionData region, double lat, double lng, int hour, Instant now, ZoneId zone) {
        // 1. Lighting
        int working = 0;
        int faulty = 0;
        for (Streetlight s : region.lights()) {
            if (GeoUtils.haversine(lat, lng, s.getLat(), s.getLng()) <= radii.lightingM()) {
                if (s.getStatus() == LightStatus.WORKING) working++;
                else faulty++;
            }
        }

        // 2. Historical incidents: severity x recency (half-life) x distance decay, boosted at night
        double density = 0;
        int incidentCount = 0;
        double lambda = Math.log(2) / Math.max(1, radii.incidentHalfLifeDays());
        boolean nightNow = SafetyEngine.nightFactor(hour) >= 0.5;
        for (IncidentRecord i : region.incidents()) {
            double d = GeoUtils.haversine(lat, lng, i.getLat(), i.getLng());
            if (d > radii.incidentsM()) continue;
            incidentCount++;
            double ageDays = Math.max(0, Duration.between(i.getOccurredAt(), now).toHours() / 24.0);
            double recency = Math.exp(-lambda * ageDays);
            double distanceDecay = 1.0 - 0.5 * (d / radii.incidentsM());
            int incidentHour = i.getOccurredAt().atZone(zone).getHour();
            boolean nightIncident = SafetyEngine.nightFactor(incidentHour) >= 0.5;
            double timeMatch = (nightNow == nightIncident) ? 1.3 : 0.8;
            density += (i.getSeverity() / 3.0) * recency * distanceDecay * timeMatch;
        }

        // 3. Infrastructure
        double infraSeverity = 0;
        int openInfra = 0;
        for (InfrastructureIssue is : region.issues()) {
            if (is.getStatus() != IssueStatus.OPEN) continue;
            if (GeoUtils.haversine(lat, lng, is.getLat(), is.getLng()) <= radii.infrastructureM()) {
                openInfra++;
                infraSeverity += is.getSeverity();
            }
        }

        // 4. Community reports (open; unverified count half; upvotes raise the weight)
        double communityWeight = 0;
        int openReports = 0;
        int verified = 0;
        for (Report r : region.reports()) {
            if (r.getStatus() == ReportStatus.RESOLVED) continue;
            if (GeoUtils.haversine(lat, lng, r.getLat(), r.getLng()) > radii.reportsM()) continue;
            openReports++;
            boolean isVerified = r.getStatus() != ReportStatus.REPORTED;
            if (isVerified) verified++;
            double w = r.getCategory().getRiskWeight() * (isVerified ? 1.0 : 0.5)
                    * (1 + Math.min(r.getUpvoteCount(), 10) * 0.08);
            communityWeight += w;
        }

        // 5. Emergency access
        Double police = null;
        Double hospital = null;
        Double fire = null;
        for (EmergencyFacility fac : region.facilities()) {
            double d = GeoUtils.haversine(lat, lng, fac.getLat(), fac.getLng());
            if (fac.getType() == FacilityType.POLICE) police = police == null ? d : Math.min(police, d);
            else if (fac.getType() == FacilityType.HOSPITAL) hospital = hospital == null ? d : Math.min(hospital, d);
            else if (fac.getType() == FacilityType.FIRE) fire = fire == null ? d : Math.min(fire, d);
        }

        // 6. Location context + crowd activity from the containing zone
        CrowdActivityZone zoneHit = containingZone(region, lat, lng);

        return new SafetyFeatures(
                Math.floorMod(hour, 24),
                zoneHit != null ? zoneHit.getAreaType() : null,
                zoneHit != null && zoneHit.isNearMainRoad(),
                zoneHit != null ? zoneHit.activityAt(hour) : null,
                working, faulty,
                density, incidentCount,
                infraSeverity, openInfra,
                police, hospital, fire,
                communityWeight, openReports, verified);
    }

    /** Zone whose circle contains the point (closest relative to its radius), else null. */
    public static CrowdActivityZone containingZone(RegionData region, double lat, double lng) {
        CrowdActivityZone best = null;
        double bestRatio = Double.MAX_VALUE;
        for (CrowdActivityZone z : region.zones()) {
            double ratio = GeoUtils.haversine(lat, lng, z.getLat(), z.getLng()) / Math.max(50, z.getRadiusM());
            if (ratio <= 1.0 && ratio < bestRatio) {
                best = z;
                bestRatio = ratio;
            }
        }
        return best;
    }

    /** Nearest zone regardless of radius (used for naming areas). */
    public static CrowdActivityZone nearestZone(Iterable<CrowdActivityZone> zones, double lat, double lng) {
        CrowdActivityZone best = null;
        double bestD = Double.MAX_VALUE;
        for (CrowdActivityZone z : zones) {
            double d = GeoUtils.haversine(lat, lng, z.getLat(), z.getLng());
            if (d < bestD) {
                best = z;
                bestD = d;
            }
        }
        return best;
    }
}
