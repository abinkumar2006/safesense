package com.safesense.engine;

import java.util.List;

/** Lat/lng bounding box used as the cheap prefilter before exact Haversine checks. */
public record BoundingBox(double minLat, double minLng, double maxLat, double maxLng) {

    public static BoundingBox around(double lat, double lng, double radiusM) {
        double dLat = GeoUtils.metersToLatDegrees(radiusM);
        double dLng = GeoUtils.metersToLngDegrees(radiusM, lat);
        return new BoundingBox(lat - dLat, lng - dLng, lat + dLat, lng + dLng);
    }

    public static BoundingBox of(List<double[]> points) {
        double minLat = Double.MAX_VALUE, minLng = Double.MAX_VALUE;
        double maxLat = -Double.MAX_VALUE, maxLng = -Double.MAX_VALUE;
        for (double[] p : points) {
            minLat = Math.min(minLat, p[0]);
            maxLat = Math.max(maxLat, p[0]);
            minLng = Math.min(minLng, p[1]);
            maxLng = Math.max(maxLng, p[1]);
        }
        return new BoundingBox(minLat, minLng, maxLat, maxLng);
    }

    public BoundingBox expand(double meters) {
        double centerLat = (minLat + maxLat) / 2;
        double dLat = GeoUtils.metersToLatDegrees(meters);
        double dLng = GeoUtils.metersToLngDegrees(meters, centerLat);
        return new BoundingBox(minLat - dLat, minLng - dLng, maxLat + dLat, maxLng + dLng);
    }

    public boolean contains(double lat, double lng) {
        return lat >= minLat && lat <= maxLat && lng >= minLng && lng <= maxLng;
    }

    public double centerLat() { return (minLat + maxLat) / 2; }

    public double centerLng() { return (minLng + maxLng) / 2; }

    /** Approximate diagonal in metres. */
    public double diagonalM() {
        return GeoUtils.haversine(minLat, minLng, maxLat, maxLng);
    }
}
