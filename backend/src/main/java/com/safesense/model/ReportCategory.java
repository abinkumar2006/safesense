package com.safesense.model;

/**
 * Community report categories.
 * severity: 1-5 base severity used for prioritisation.
 * riskWeight: how strongly an open report of this kind lowers the community signal of the engine.
 */
public enum ReportCategory {
    FAULTY_STREETLIGHT("Faulty streetlight", 4, 0.8),
    DAMAGED_ROAD("Damaged road", 3, 0.6),
    UNSAFE_LOCATION("Unsafe location", 4, 1.0),
    TRAFFIC_ISSUE("Traffic issue", 2, 0.4),
    HARASSMENT_INCIDENT("Harassment / incident", 5, 1.4),
    OTHER("Other", 2, 0.4);

    private final String label;
    private final int severity;
    private final double riskWeight;

    ReportCategory(String label, int severity, double riskWeight) {
        this.label = label;
        this.severity = severity;
        this.riskWeight = riskWeight;
    }

    public String getLabel() { return label; }
    public int getSeverity() { return severity; }
    public double getRiskWeight() { return riskWeight; }
}
