package com.safesense.engine;

import com.safesense.model.Enums.AreaType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Safety Intelligence Engine - transparent weighted-rule model.
 *
 * <pre>
 *   score = Σ (w_i · s_i) / Σ w_i                     s_i = sub-score of signal i (0-100, higher = safer)
 *   impact_i = (w_i / Σ w) · (s_i − 60)               contribution relative to a neutral baseline of 60
 * </pre>
 *
 * Signals: location context, time of day, lighting, crowd activity, historical incidents,
 * infrastructure condition, emergency access and community reports. Night-sensitive signals are
 * blended with a night factor nf ∈ [0,1] (0 = full daylight, 1 = deep night).
 *
 * The engine only depends on {@link SafetyFeatures}, so it can be swapped for a trained model later.
 */
@Component
public class SafetyEngine {

    static final double BASELINE = 60.0;

    private final SafetyEngineProperties props;

    public SafetyEngine(SafetyEngineProperties props) {
        this.props = props == null ? SafetyEngineProperties.defaults() : props.withDefaults();
    }

    public SafetyEngineProperties properties() {
        return props;
    }

    /** 0 = daylight, 1 = deep night, with dusk/dawn transitions. */
    public static double nightFactor(int hour) {
        return switch (Math.floorMod(hour, 24)) {
            case 7, 8, 9, 10, 11, 12, 13, 14, 15, 16 -> 0.0;
            case 17 -> 0.15;
            case 18 -> 0.4;
            case 19 -> 0.65;
            case 20 -> 0.85;
            case 6 -> 0.3;
            case 5 -> 0.65;
            case 4 -> 0.85;
            default -> 1.0; // 21:00 - 03:59
        };
    }

    public ScoreResult score(SafetyFeatures f) {
        SafetyEngineProperties.Weights w = props.weights();
        double nf = nightFactor(f.hour());

        List<Raw> raws = new ArrayList<>(8);
        raws.add(location(f, nf, w.location()));
        raws.add(timeOfDay(f, nf, w.time()));
        raws.add(lighting(f, nf, w.lighting()));
        raws.add(crowd(f, nf, w.crowd()));
        raws.add(incidents(f, w.incidents()));
        raws.add(infrastructure(f, w.infrastructure()));
        raws.add(emergency(f, w.emergency()));
        raws.add(community(f, w.community()));

        double total = w.total();
        double weighted = 0;
        for (Raw r : raws) weighted += r.weight * r.subScore;
        int score = (int) Math.round(clamp(weighted / total));

        List<ScoreResult.Factor> factors = new ArrayList<>(raws.size());
        for (Raw r : raws) {
            double nw = r.weight / total;
            double impact = Math.round(nw * (r.subScore - BASELINE) * 10.0) / 10.0;
            String tone = r.subScore >= 70 ? "positive" : (r.subScore < 50 ? "negative" : "neutral");
            factors.add(new ScoreResult.Factor(r.key, r.label, (int) Math.round(r.subScore),
                    Math.round(nw * 1000.0) / 1000.0, impact, r.text, tone));
        }
        factors.sort(Comparator.comparingDouble((ScoreResult.Factor x) -> Math.abs(x.impact())).reversed());

        SafetyBand band = SafetyBand.of(score);
        String headline = headline(score, raws);
        return new ScoreResult(score, band.name(), band.getLabel(), band.getColor(), headline, factors,
                Math.floorMod(f.hour(), 24));
    }

    // ------------------------------------------------------------------ signals

    private Raw location(SafetyFeatures f, double nf, double weight) {
        AreaType type = f.areaType();
        double s;
        String desc;
        if (type == null) {
            s = 55;
            desc = "Area context unknown";
        } else {
            s = switch (type) {
                case COMMERCIAL -> 80;
                case TRANSIT -> 76;
                case RESIDENTIAL -> 70;
                case PARK -> 55;
                case INDUSTRIAL -> 45;
                case ISOLATED -> 30;
            };
            if (type == AreaType.PARK || type == AreaType.INDUSTRIAL || type == AreaType.ISOLATED) {
                s -= 12 * nf; // these areas empty out after dark
            }
            desc = capitalize(type.name().toLowerCase(Locale.ROOT)) + " area";
        }
        if (f.nearMainRoad()) {
            s += 12;
            desc += " on a main road";
        } else if (type != null) {
            desc += ", away from main roads";
        }
        return new Raw("LOCATION", "Location context", weight, clamp(s), desc,
                "isolated surroundings", "busy main-road area");
    }

    private Raw timeOfDay(SafetyFeatures f, double nf, double weight) {
        double s = 100 - 70 * nf;
        String text;
        if (nf == 0) text = String.format(Locale.ROOT, "Daytime (%02d:00)", f.hour());
        else if (nf < 0.7) text = String.format(Locale.ROOT, "Evening / dawn hours (%02d:00)", f.hour());
        else text = String.format(Locale.ROOT, "Late-night hours (%02d:00) carry more risk", f.hour());
        return new Raw("TIME", "Time of day", weight, clamp(s), text, "late-night hours", "daytime");
    }

    private Raw lighting(SafetyFeatures f, double nf, double weight) {
        int working = f.workingLights();
        int faulty = f.faultyLights();
        int total = working + faulty;
        double nightScore;
        if (total == 0) {
            nightScore = 15;
        } else {
            double ratio = (double) working / total;
            double coverage = Math.min(1.0, working / 3.0);
            nightScore = 15 + 85 * coverage * ratio;
        }
        double s = 92 * (1 - nf) + nightScore * nf;

        String text;
        if (total == 0) {
            text = nf > 0 ? "No streetlights within 150 m" : "Daylight now; no streetlights within 150 m for after dark";
        } else if (faulty > 0) {
            text = String.format(Locale.ROOT, "%d of %d nearby streetlights are faulty", faulty, total)
                    + (nf == 0 ? " (matters after dark)" : "");
        } else {
            text = String.format(Locale.ROOT, "%d working streetlight%s nearby", working, working == 1 ? "" : "s");
        }
        return new Raw("LIGHTING", "Lighting", weight, clamp(s), text, "poor lighting", "good lighting");
    }

    private Raw crowd(SafetyFeatures f, double nf, double weight) {
        int a = f.activityLevel() == null ? 50 : f.activityLevel();
        double s = 20 + 0.8 * a;
        boolean isolated = nf >= 0.5 && a < 30;
        if (isolated) s -= 20; // isolation penalty
        String text;
        if (f.activityLevel() == null) text = "Crowd activity unknown here";
        else if (isolated) text = "Low activity — area is isolated at this hour (" + a + "/100)";
        else if (a < 40) text = "Low activity (" + a + "/100)";
        else if (a < 70) text = "Moderate activity (" + a + "/100)";
        else text = "Busy, people around (" + a + "/100)";
        return new Raw("CROWD", "Crowd activity", weight, clamp(s), text, "low activity", "active area");
    }

    private Raw incidents(SafetyFeatures f, double weight) {
        double s = 100 * Math.exp(-f.incidentDensity() / 2.5);
        String text;
        if (f.incidentCount() == 0) text = "No recorded incidents within 400 m";
        else if (s < 50) text = "Higher historical incident density (" + f.incidentCount() + " incidents within 400 m)";
        else text = f.incidentCount() + " past incident" + (f.incidentCount() == 1 ? "" : "s") + " within 400 m, mostly old or minor";
        return new Raw("INCIDENTS", "Historical incidents", weight, clamp(s), text,
                "higher historical incident density", "few past incidents");
    }

    private Raw infrastructure(SafetyFeatures f, double weight) {
        double s = 100 * Math.exp(-f.infraSeverity() / 8.0);
        String text = f.openInfraCount() == 0
                ? "No open road or infrastructure defects nearby"
                : f.openInfraCount() + " open infrastructure issue" + (f.openInfraCount() == 1 ? "" : "s") + " nearby";
        return new Raw("INFRASTRUCTURE", "Infrastructure", weight, clamp(s), text,
                "damaged infrastructure", "sound infrastructure");
    }

    private Raw emergency(SafetyFeatures f, double weight) {
        double police = distanceScore(f.policeDistanceM());
        double hospital = distanceScore(f.hospitalDistanceM());
        double fire = distanceScore(f.fireDistanceM());
        double s = 0.5 * police + 0.35 * hospital + 0.15 * fire;
        String text = f.policeDistanceM() == null
                ? "No police station on record nearby"
                : "Police " + formatDistance(f.policeDistanceM())
                + (f.hospitalDistanceM() != null ? ", hospital " + formatDistance(f.hospitalDistanceM()) : "");
        return new Raw("EMERGENCY", "Emergency access", weight, clamp(s), text,
                "distant emergency services", "emergency help nearby");
    }

    private Raw community(SafetyFeatures f, double weight) {
        double s = 100 * Math.exp(-f.communityWeight() / 3.0);
        String text;
        if (f.openReportCount() == 0) text = "No open community reports nearby";
        else text = f.openReportCount() + " open community report" + (f.openReportCount() == 1 ? "" : "s")
                + " nearby" + (f.verifiedReportCount() > 0 ? " (" + f.verifiedReportCount() + " verified)" : "");
        return new Raw("COMMUNITY", "Community reports", weight, clamp(s), text,
                "multiple open community reports", "no open reports");
    }

    // ------------------------------------------------------------------ explanation

    private String headline(int score, List<Raw> raws) {
        List<Raw> negatives = raws.stream()
                .filter(r -> r.subScore < 50)
                .sorted(Comparator.comparingDouble((Raw r) -> r.weight * (r.subScore - BASELINE)))
                .limit(3)
                .toList();
        if (score >= 70) {
            List<Raw> positives = raws.stream()
                    .filter(r -> r.subScore >= 70)
                    .sorted(Comparator.comparingDouble((Raw r) -> r.weight * (r.subScore - BASELINE)).reversed())
                    .limit(negatives.isEmpty() ? 3 : 2)
                    .toList();
            String good = positives.isEmpty() ? "No significant risk signals"
                    : capitalize(String.join(" + ", positives.stream().map(r -> r.positivePhrase).toList()));
            String caveat = negatives.isEmpty() ? "" : ", but " + negatives.get(0).riskPhrase;
            return good + caveat + " → relatively safe";
        }
        if (!negatives.isEmpty()) {
            String joined = String.join(" + ", negatives.stream().map(r -> r.riskPhrase).toList());
            return capitalize(joined) + " → " + (score < 40 ? "high risk" : "elevated risk");
        }
        return "Mixed signals → exercise caution";
    }

    // ------------------------------------------------------------------ helpers

    /** 100 within 500 m, falling linearly to 20 at 5 km; 30 when unknown. */
    static double distanceScore(Double meters) {
        if (meters == null) return 30;
        if (meters <= 500) return 100;
        if (meters >= 5000) return 20;
        return 100 - 80 * (meters - 500) / 4500.0;
    }

    static String formatDistance(double meters) {
        if (meters < 1000) return Math.round(meters / 10.0) * 10 + " m away";
        return String.format(Locale.ROOT, "%.1f km away", meters / 1000.0);
    }

    static double clamp(double v) {
        return Math.max(0, Math.min(100, v));
    }

    static String capitalize(String s) {
        if (s == null || s.isEmpty()) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private record Raw(String key, String label, double weight, double subScore, String text,
                       String riskPhrase, String positivePhrase) { }
}
