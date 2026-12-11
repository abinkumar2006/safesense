package com.safesense.engine;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Weights and radii of the Safety Intelligence Engine (application.yml, prefix "safety").
 * Weights are normalised by their sum, so only their relative size matters.
 */
@ConfigurationProperties(prefix = "safety")
public record SafetyEngineProperties(Weights weights, Radii radii) {

    public record Weights(double location, double time, double lighting, double crowd,
                          double incidents, double infrastructure, double emergency, double community) {
        public double total() {
            return location + time + lighting + crowd + incidents + infrastructure + emergency + community;
        }
    }

    public record Radii(double lightingM, double incidentsM, double infrastructureM, double reportsM,
                        double incidentHalfLifeDays) { }

    public static SafetyEngineProperties defaults() {
        return new SafetyEngineProperties(
                new Weights(0.10, 0.10, 0.18, 0.14, 0.18, 0.08, 0.10, 0.12),
                new Radii(150, 400, 250, 300, 180));
    }

    /** Returns these properties with any missing section replaced by the defaults. */
    public SafetyEngineProperties withDefaults() {
        SafetyEngineProperties d = defaults();
        Weights w = (weights == null || weights.total() <= 0) ? d.weights() : weights;
        Radii r = (radii == null || radii.lightingM() <= 0) ? d.radii() : radii;
        return new SafetyEngineProperties(w, r);
    }
}
