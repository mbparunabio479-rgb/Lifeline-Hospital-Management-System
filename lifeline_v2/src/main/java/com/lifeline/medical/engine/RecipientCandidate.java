package com.lifeline.medical.engine;

/**
 * Plain Java value object (no JPA / Spring annotations at all) carrying the
 * three raw inputs the Dynamic Allocation Algorithm scores on, plus the
 * computed result. Kept framework-free on purpose: the spec calls for a
 * "pure Java" engine, so this class and AllocationEngine below have zero
 * dependency on Spring or Hibernate and can be unit-tested in isolation.
 *
 * A candidate comes from one of two sources, distinguished by which ID
 * field is non-null:
 *   - admissionId: the patient currently has an active hospital admission
 *     (the original behavior — urgency comes from that stay).
 *   - recipientRequestId: the patient has a standing waitlist entry for
 *     this kind of specimen, independent of whether they're admitted right
 *     now (the transplant-waitlist model). Exactly one of the two is set;
 *     the service layer that builds these objects enforces that, not this
 *     class.
 */
public class RecipientCandidate {

    private final Long admissionId;
    private final Long recipientRequestId;
    private final Long patientId;
    private final String patientName;
    private final int urgencyScore;       // 1-100, higher = more critical
    private final double distanceKm;      // distance from organ's origin hospital
    private final boolean tissueMatch;    // true if HLA markers match the specimen

    private double priorityScore;         // computed by AllocationEngine
    private String scoreBreakdown;        // human-readable explanation for the dashboard

    /** Constructs a candidate sourced from an active hospital admission. */
    public RecipientCandidate(Long admissionId, Long patientId, String patientName,
                               int urgencyScore, double distanceKm, boolean tissueMatch) {
        this.admissionId = admissionId;
        this.recipientRequestId = null;
        this.patientId = patientId;
        this.patientName = patientName;
        this.urgencyScore = urgencyScore;
        this.distanceKm = distanceKm;
        this.tissueMatch = tissueMatch;
    }

    /** Constructs a candidate sourced from a standing waitlist request (no active admission required). */
    public static RecipientCandidate fromWaitlistRequest(Long recipientRequestId, Long patientId, String patientName,
                                                           int urgencyScore, double distanceKm, boolean tissueMatch) {
        return new RecipientCandidate(recipientRequestId, patientId, patientName, urgencyScore, distanceKm, tissueMatch, true);
    }

    private RecipientCandidate(Long sourceId, Long patientId, String patientName,
                                int urgencyScore, double distanceKm, boolean tissueMatch, boolean isWaitlist) {
        this.admissionId = isWaitlist ? null : sourceId;
        this.recipientRequestId = isWaitlist ? sourceId : null;
        this.patientId = patientId;
        this.patientName = patientName;
        this.urgencyScore = urgencyScore;
        this.distanceKm = distanceKm;
        this.tissueMatch = tissueMatch;
    }

    public Long getAdmissionId() { return admissionId; }
    public Long getRecipientRequestId() { return recipientRequestId; }
    public boolean isFromWaitlist() { return recipientRequestId != null; }
    public Long getPatientId() { return patientId; }
    public String getPatientName() { return patientName; }
    public int getUrgencyScore() { return urgencyScore; }
    public double getDistanceKm() { return distanceKm; }
    public boolean isTissueMatch() { return tissueMatch; }

    public double getPriorityScore() { return priorityScore; }
    public void setPriorityScore(double priorityScore) { this.priorityScore = priorityScore; }

    public String getScoreBreakdown() { return scoreBreakdown; }
    public void setScoreBreakdown(String scoreBreakdown) { this.scoreBreakdown = scoreBreakdown; }
}
