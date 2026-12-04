package com.lifeline.medical.engine;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AllocationEngineTest {

    private final AllocationEngine engine = new AllocationEngine();

    @Test
    void higherUrgencyOutranksLowerUrgencyWhenOtherFactorsEqual() {
        RecipientCandidate critical = new RecipientCandidate(1L, 1L, "Critical Patient", 95, 100.0, true);
        RecipientCandidate routine = new RecipientCandidate(2L, 2L, "Routine Patient", 20, 100.0, true);

        List<RecipientCandidate> candidates = new ArrayList<>(List.of(routine, critical));
        List<RecipientCandidate> ranked = engine.rankCandidates(candidates);

        assertEquals("Critical Patient", ranked.get(0).getPatientName());
        assertTrue(ranked.get(0).getPriorityScore() > ranked.get(1).getPriorityScore());
    }

    @Test
    void closerHospitalOutranksFartherHospitalWhenUrgencyAndTissueEqual() {
        RecipientCandidate near = new RecipientCandidate(1L, 1L, "Near Patient", 50, 10.0, false);
        RecipientCandidate far = new RecipientCandidate(2L, 2L, "Far Patient", 50, 1800.0, false);

        List<RecipientCandidate> candidates = new ArrayList<>(List.of(far, near));
        List<RecipientCandidate> ranked = engine.rankCandidates(candidates);

        assertEquals("Near Patient", ranked.get(0).getPatientName());
    }

    @Test
    void tissueMatchAddsScoreOverNonMatch() {
        RecipientCandidate matched = new RecipientCandidate(1L, 1L, "Matched Patient", 50, 500.0, true);
        RecipientCandidate unmatched = new RecipientCandidate(2L, 2L, "Unmatched Patient", 50, 500.0, false);

        List<RecipientCandidate> candidates = new ArrayList<>(List.of(unmatched, matched));
        List<RecipientCandidate> ranked = engine.rankCandidates(candidates);

        assertEquals("Matched Patient", ranked.get(0).getPatientName());
        assertEquals(20.0, ranked.get(0).getPriorityScore() - ranked.get(1).getPriorityScore(), 0.01);
    }

    @Test
    void haversineDistanceBetweenSameCoordinatesIsZero() {
        double distance = AllocationEngine.haversineKm(13.0612, 80.2529, 13.0612, 80.2529);
        assertEquals(0.0, distance, 0.001);
    }

    @Test
    void haversineDistanceBetweenChennaiAndDelhiIsRoughlyCorrect() {
        // Apollo Hospitals Chennai vs AIIMS New Delhi from the seed data —
        // real-world straight-line distance is approximately 1750 km.
        double distance = AllocationEngine.haversineKm(13.0612, 80.2529, 28.5672, 77.2100);
        assertTrue(distance > 1600 && distance < 1900,
            "Expected distance roughly between 1600-1900km, got " + distance);
    }

    @Test
    void priorityScoreNeverExceedsOneHundred() {
        RecipientCandidate maxedOut = new RecipientCandidate(1L, 1L, "Best Case", 100, 0.0, true);
        List<RecipientCandidate> ranked = engine.rankCandidates(new ArrayList<>(List.of(maxedOut)));

        assertEquals(100.0, ranked.get(0).getPriorityScore(), 0.01);
    }
}
