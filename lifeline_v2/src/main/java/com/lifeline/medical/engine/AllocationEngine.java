package com.lifeline.medical.engine;

import java.util.List;
import java.util.Comparator;

/*
 * Weighting model (tunable via the constants below):
 *   - Medical urgency:   50% of the score. Directly proportional — a 95/100 urgency case outweighs a 40/100 case.
 *   - Geographic distance: 30% of the score. Closer hospitals score higher since cold-chain viability windows are time-limited; 
 *                          modeled as an inverse decay curve
 *                          rather than a hard cutoff.
 *   - Tissue match:      20% of the score. A binary HLA-marker match bonus, since mismatch dramatically raises
 *                        rejection risk post-transplant.
 */
public class AllocationEngine {

    private static final double URGENCY_WEIGHT = 0.50;
    private static final double DISTANCE_WEIGHT = 0.30;
    private static final double TISSUE_WEIGHT = 0.20;
    private static final double MAX_RELEVANT_DISTANCE_KM = 2000.0;

    public List<RecipientCandidate> rankCandidates(List<RecipientCandidate> candidates) {
        for (RecipientCandidate candidate : candidates) {
            double urgencyComponent = scoreUrgency(candidate.getUrgencyScore());
            double distanceComponent = scoreDistance(candidate.getDistanceKm());
            double tissueComponent = scoreTissueMatch(candidate.isTissueMatch());

            double total = urgencyComponent + distanceComponent + tissueComponent;
            candidate.setPriorityScore(round2(total));

            candidate.setScoreBreakdown(String.format(
                "Urgency %.1f/%.1f + Distance %.1f/%.1f + Tissue %.1f/%.1f = %.1f",
                urgencyComponent, URGENCY_WEIGHT * 100,
                distanceComponent, DISTANCE_WEIGHT * 100,
                tissueComponent, TISSUE_WEIGHT * 100,
                total
            ));
        }

        candidates.sort(Comparator.comparingDouble(RecipientCandidate::getPriorityScore).reversed());
        return candidates;
    }

    private double scoreUrgency(int urgencyScore) {
        double clamped = Math.max(0, Math.min(100, urgencyScore));
        return (clamped / 100.0) * URGENCY_WEIGHT * 100;
    }

    private double scoreDistance(double distanceKm) {
        double clamped = Math.max(0, Math.min(MAX_RELEVANT_DISTANCE_KM, distanceKm));
        double proximityFactor = 1.0 - (clamped / MAX_RELEVANT_DISTANCE_KM);
        return proximityFactor * DISTANCE_WEIGHT * 100;
    }

    private double scoreTissueMatch(boolean tissueMatch) {
        return tissueMatch ? TISSUE_WEIGHT * 100 : 0.0;
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final double EARTH_RADIUS_KM = 6371.0;

        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                 + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                 * Math.sin(dLon / 2) * Math.sin(dLon / 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
