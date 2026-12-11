package com.safesense.engine;

/** Output bands: 70-100 Relatively Safe, 40-69 Exercise Caution, 0-39 High Risk. */
public enum SafetyBand {
    SAFE("Relatively Safe", "green"),
    CAUTION("Exercise Caution", "amber"),
    HIGH_RISK("High Risk", "red");

    private final String label;
    private final String color;

    SafetyBand(String label, String color) {
        this.label = label;
        this.color = color;
    }

    public String getLabel() { return label; }

    public String getColor() { return color; }

    public static SafetyBand of(int score) {
        if (score >= 70) return SAFE;
        if (score >= 40) return CAUTION;
        return HIGH_RISK;
    }
}
