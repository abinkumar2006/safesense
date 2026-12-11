package com.safesense.engine;

import java.util.List;

/**
 * Engine output: the Dynamic Safety Score plus its explanation.
 *
 * @param score    0-100, higher = safer
 * @param band     SAFE / CAUTION / HIGH_RISK
 * @param label    "Relatively Safe" / "Exercise Caution" / "High Risk"
 * @param color    green / amber / red
 * @param headline one-line reason, e.g. "Poor lighting + low activity + higher historical incident density → elevated risk"
 * @param factors  all factors ranked by the size of their impact
 * @param hour     hour of day the score applies to
 */
public record ScoreResult(int score, String band, String label, String color, String headline,
                          List<Factor> factors, int hour) {

    /**
     * One explained factor.
     *
     * @param key      LIGHTING, CROWD, ...
     * @param label    display name
     * @param subScore 0-100 for this signal alone
     * @param weight   normalised weight (sums to 1 across factors)
     * @param impact   points this factor adds (+) or removes (-) relative to a neutral baseline of 60
     * @param text     human-readable evidence
     * @param tone     "positive", "neutral" or "negative"
     */
    public record Factor(String key, String label, int subScore, double weight, double impact,
                         String text, String tone) { }
}
