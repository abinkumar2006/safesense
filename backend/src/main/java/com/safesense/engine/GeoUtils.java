package com.safesense.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Geographic helpers: Haversine distance, bounding boxes, polyline measurement and sampling.
 * Points are double[]{lat, lng}.
 */
public final class GeoUtils {

    public static final double EARTH_RADIUS_M = 6_371_000.0;

    private GeoUtils() { }

    /** Great-circle distance in metres (Haversine formula). */
    public static double haversine(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    public static double haversine(double[] a, double[] b) {
        return haversine(a[0], a[1], b[0], b[1]);
    }

    public static double metersToLatDegrees(double meters) {
        return meters / 111_320.0;
    }

    public static double metersToLngDegrees(double meters, double atLat) {
        double cos = Math.cos(Math.toRadians(atLat));
        return meters / (111_320.0 * Math.max(0.01, cos));
    }

    /** Distance in metres from point p to segment a-b (local equirectangular projection; fine for < 50 km). */
    public static double pointToSegment(double[] p, double[] a, double[] b) {
        double refLat = Math.toRadians(p[0]);
        double ax = Math.toRadians(a[1]) * Math.cos(refLat) * EARTH_RADIUS_M;
        double ay = Math.toRadians(a[0]) * EARTH_RADIUS_M;
        double bx = Math.toRadians(b[1]) * Math.cos(refLat) * EARTH_RADIUS_M;
        double by = Math.toRadians(b[0]) * EARTH_RADIUS_M;
        double px = Math.toRadians(p[1]) * Math.cos(refLat) * EARTH_RADIUS_M;
        double py = Math.toRadians(p[0]) * EARTH_RADIUS_M;
        double dx = bx - ax;
        double dy = by - ay;
        double len2 = dx * dx + dy * dy;
        double t = len2 == 0 ? 0 : ((px - ax) * dx + (py - ay) * dy) / len2;
        t = Math.max(0, Math.min(1, t));
        double cx = ax + t * dx;
        double cy = ay + t * dy;
        return Math.hypot(px - cx, py - cy);
    }

    /** Smallest distance in metres from p to any segment of the polyline. */
    public static double pointToPolyline(double[] p, List<double[]> line) {
        if (line == null || line.isEmpty()) return Double.MAX_VALUE;
        if (line.size() == 1) return haversine(p, line.get(0));
        double best = Double.MAX_VALUE;
        for (int i = 0; i < line.size() - 1; i++) {
            best = Math.min(best, pointToSegment(p, line.get(i), line.get(i + 1)));
        }
        return best;
    }

    /** Cumulative distances along a polyline; result[i] = metres from start to vertex i. */
    public static double[] cumulative(List<double[]> line) {
        double[] cum = new double[line.size()];
        for (int i = 1; i < line.size(); i++) {
            cum[i] = cum[i - 1] + haversine(line.get(i - 1), line.get(i));
        }
        return cum;
    }

    public static double length(List<double[]> line) {
        if (line.size() < 2) return 0;
        double[] cum = cumulative(line);
        return cum[cum.length - 1];
    }

    /** Point at distance d (metres) along the polyline. */
    public static double[] pointAt(List<double[]> line, double[] cum, double d) {
        if (d <= 0) return line.get(0).clone();
        int last = line.size() - 1;
        if (d >= cum[last]) return line.get(last).clone();
        int i = 1;
        while (i < last && cum[i] < d) i++;
        double segLen = cum[i] - cum[i - 1];
        double t = segLen == 0 ? 0 : (d - cum[i - 1]) / segLen;
        double[] a = line.get(i - 1);
        double[] b = line.get(i);
        return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
    }

    /** Sub-polyline between distances d0 and d1, including interpolated end points. */
    public static List<double[]> slice(List<double[]> line, double[] cum, double d0, double d1) {
        List<double[]> out = new ArrayList<>();
        out.add(pointAt(line, cum, d0));
        for (int i = 0; i < line.size(); i++) {
            if (cum[i] > d0 && cum[i] < d1) out.add(line.get(i).clone());
        }
        out.add(pointAt(line, cum, d1));
        return out;
    }

    /** Straight line from a to b with a vertex every ~stepM metres. */
    public static List<double[]> densify(double[] a, double[] b, double stepM) {
        double d = haversine(a, b);
        int n = Math.max(1, (int) Math.ceil(d / stepM));
        List<double[]> out = new ArrayList<>(n + 1);
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n;
            out.add(new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t});
        }
        return out;
    }

    /** Keeps at most maxPoints vertices (always first and last) by uniform striding. */
    public static List<double[]> downsample(List<double[]> line, int maxPoints) {
        if (line.size() <= maxPoints) return line;
        List<double[]> out = new ArrayList<>(maxPoints);
        double step = (line.size() - 1) / (double) (maxPoints - 1);
        for (int i = 0; i < maxPoints; i++) {
            out.add(line.get((int) Math.round(i * step)));
        }
        return out;
    }

    /** Rounds coordinates to 6 decimals (~10 cm) to keep JSON small. */
    public static double round6(double v) {
        return Math.round(v * 1e6) / 1e6;
    }
}
