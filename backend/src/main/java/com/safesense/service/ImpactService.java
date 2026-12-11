package com.safesense.service;

import com.safesense.engine.ScoreResult;
import com.safesense.model.ImpactMeasurement;
import com.safesense.model.SafetyScoreSnapshot;
import com.safesense.repository.ImpactMeasurementRepository;
import com.safesense.repository.SafetyScoreSnapshotRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Impact measurement - the key differentiator. Scores a place at a fixed night hour (22:00) before and
 * after an intervention, so a corridor going from e.g. 38 to 78 is measured, not assumed.
 */
@Service
public class ImpactService {

    /** Both before and after are scored at this hour so they are comparable. */
    public static final int MEASURE_HOUR = 22;

    private final ImpactMeasurementRepository measurements;
    private final SafetyScoreSnapshotRepository snapshots;
    private final SafetyService safety;

    public ImpactService(ImpactMeasurementRepository measurements, SafetyScoreSnapshotRepository snapshots,
                         SafetyService safety) {
        this.measurements = measurements;
        this.snapshots = snapshots;
        this.safety = safety;
    }

    public ScoreResult measure(double lat, double lng) {
        return safety.scoreAt(lat, lng, MEASURE_HOUR);
    }

    @Transactional
    public ImpactMeasurement record(Long corridorId, Long reportId, String title, double lat, double lng,
                                    ScoreResult before, ScoreResult after, String intervention) {
        ImpactMeasurement m = new ImpactMeasurement();
        m.setCorridorId(corridorId);
        m.setReportId(reportId);
        m.setTitle(title.length() > 160 ? title.substring(0, 159) : title);
        m.setLat(lat);
        m.setLng(lng);
        m.setBeforeScore(before.score());
        m.setAfterScore(after.score());
        m.setScoreHour(MEASURE_HOUR);
        m.setIntervention(intervention != null && intervention.length() > 500 ? intervention.substring(0, 499) : intervention);
        m.setBeforeHeadline(trim(before.headline()));
        m.setAfterHeadline(trim(after.headline()));
        m.setMeasuredAt(Instant.now());
        measurements.save(m);

        String label = corridorId != null ? "corridor:" + corridorId : "report:" + reportId;
        Instant now = Instant.now();
        snapshots.save(new SafetyScoreSnapshot(label, lat, lng, before.score(), MEASURE_HOUR, now.minusSeconds(60)));
        snapshots.save(new SafetyScoreSnapshot(label, lat, lng, after.score(), MEASURE_HOUR, now));
        return m;
    }

    private static String trim(String s) {
        if (s == null) return null;
        return s.length() > 300 ? s.substring(0, 299) : s;
    }
}
