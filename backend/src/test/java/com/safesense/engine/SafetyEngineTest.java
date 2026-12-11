package com.safesense.engine;

import com.safesense.model.Enums.AreaType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests for the rule-based Safety Intelligence Engine (no Spring context). */
class SafetyEngineTest {

    private final SafetyEngine engine = new SafetyEngine(SafetyEngineProperties.defaults());

    /** A reasonable, average location used as the baseline for each comparison. */
    private SafetyFeatures base(int hour) {
        return new SafetyFeatures(hour, AreaType.RESIDENTIAL, true, 50,
                4, 0,          // lights: working, faulty
                0.5, 2,        // incident density, count
                0, 0,          // infrastructure
                600.0, 1200.0, 2000.0,
                0, 0, 0);
    }

    @Test
    @DisplayName("Night is riskier than day for the same place")
    void nightIsRiskierThanDay() {
        ScoreResult day = engine.score(base(13));
        ScoreResult night = engine.score(base(23));
        assertThat(night.score()).isLessThan(day.score());
        assertThat(day.hour()).isEqualTo(13);
        assertThat(night.hour()).isEqualTo(23);
    }

    @Test
    @DisplayName("A lit street scores higher than an unlit one at night")
    void litBeatsUnlitAtNight() {
        SafetyFeatures lit = base(22);
        SafetyFeatures unlit = new SafetyFeatures(22, AreaType.RESIDENTIAL, true, 50, 0, 5, 0.5, 2, 0, 0,
                600.0, 1200.0, 2000.0, 0, 0, 0);
        ScoreResult litScore = engine.score(lit);
        ScoreResult unlitScore = engine.score(unlit);
        assertThat(unlitScore.score()).isLessThan(litScore.score() - 10);
        assertThat(unlitScore.headline().toLowerCase()).contains("poor lighting");
        assertThat(factor(unlitScore, "LIGHTING").tone()).isEqualTo("negative");
    }

    @Test
    @DisplayName("Lighting matters far less in daylight")
    void lightingMattersLessByDay() {
        SafetyFeatures unlitDay = new SafetyFeatures(12, AreaType.RESIDENTIAL, true, 50, 0, 5, 0.5, 2, 0, 0,
                600.0, 1200.0, 2000.0, 0, 0, 0);
        SafetyFeatures unlitNight = unlitDay.atHour(23);
        int dayGap = engine.score(base(12)).score() - engine.score(unlitDay).score();
        int nightGap = engine.score(base(23)).score() - engine.score(unlitNight).score();
        assertThat(dayGap).isLessThan(nightGap);
    }

    @Test
    @DisplayName("An isolated place scores lower than a crowded one at night")
    void isolatedVsCrowded() {
        SafetyFeatures crowded = new SafetyFeatures(22, AreaType.COMMERCIAL, true, 85, 4, 0, 0.5, 2, 0, 0,
                600.0, 1200.0, 2000.0, 0, 0, 0);
        SafetyFeatures isolated = new SafetyFeatures(22, AreaType.ISOLATED, false, 10, 4, 0, 0.5, 2, 0, 0,
                600.0, 1200.0, 2000.0, 0, 0, 0);
        ScoreResult c = engine.score(crowded);
        ScoreResult i = engine.score(isolated);
        assertThat(i.score()).isLessThan(c.score());
        assertThat(factor(i, "CROWD").text()).containsIgnoringCase("isolated");
    }

    @Test
    @DisplayName("Dense recent incidents and open reports push the score into High Risk with an explanation")
    void highRiskExplanation() {
        SafetyFeatures bad = new SafetyFeatures(23, AreaType.INDUSTRIAL, false, 8, 1, 6, 9.0, 14, 7, 2,
                3500.0, 4000.0, 4500.0, 4.0, 4, 3);
        ScoreResult r = engine.score(bad);
        assertThat(r.score()).isLessThan(40);
        assertThat(r.band()).isEqualTo("HIGH_RISK");
        assertThat(r.label()).isEqualTo("High Risk");
        assertThat(r.color()).isEqualTo("red");
        assertThat(r.headline()).contains("→");
        assertThat(r.factors()).hasSize(8);
        // ranked by absolute impact
        for (int k = 1; k < r.factors().size(); k++) {
            assertThat(Math.abs(r.factors().get(k - 1).impact())).isGreaterThanOrEqualTo(Math.abs(r.factors().get(k).impact()));
        }
    }

    @Test
    @DisplayName("A well-lit, busy daytime area is Relatively Safe")
    void safeArea() {
        SafetyFeatures good = new SafetyFeatures(11, AreaType.COMMERCIAL, true, 90, 6, 0, 0, 0, 0, 0,
                300.0, 400.0, 900.0, 0, 0, 0);
        ScoreResult r = engine.score(good);
        assertThat(r.score()).isGreaterThanOrEqualTo(70);
        assertThat(r.band()).isEqualTo("SAFE");
        assertThat(r.headline()).endsWith("relatively safe");
    }

    @Test
    @DisplayName("Bands follow the 70 / 40 thresholds")
    void bands() {
        assertThat(SafetyBand.of(100)).isEqualTo(SafetyBand.SAFE);
        assertThat(SafetyBand.of(70)).isEqualTo(SafetyBand.SAFE);
        assertThat(SafetyBand.of(69)).isEqualTo(SafetyBand.CAUTION);
        assertThat(SafetyBand.of(40)).isEqualTo(SafetyBand.CAUTION);
        assertThat(SafetyBand.of(39)).isEqualTo(SafetyBand.HIGH_RISK);
        assertThat(SafetyBand.of(0)).isEqualTo(SafetyBand.HIGH_RISK);
    }

    @Test
    @DisplayName("Scores stay within 0-100 and normalised weights sum to 1")
    void boundsAndWeights() {
        for (int h = 0; h < 24; h++) {
            ScoreResult r = engine.score(base(h));
            assertThat(r.score()).isBetween(0, 100);
            double sum = r.factors().stream().mapToDouble(ScoreResult.Factor::weight).sum();
            assertThat(sum).isBetween(0.99, 1.01);
        }
    }

    @Test
    @DisplayName("Haversine distance is accurate for a known pair")
    void haversine() {
        // Chennai Central -> Egmore station is roughly 1.9 km
        double d = GeoUtils.haversine(13.0827, 80.2757, 13.0780, 80.2610);
        assertThat(d).isBetween(1500.0, 2000.0);
    }

    private static ScoreResult.Factor factor(ScoreResult r, String key) {
        return r.factors().stream().filter(f -> f.key().equals(key)).findFirst().orElseThrow();
    }
}
