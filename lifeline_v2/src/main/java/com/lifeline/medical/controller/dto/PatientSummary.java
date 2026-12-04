package com.lifeline.medical.controller.dto;

/**
 * Plain view-model for a patient search result row: just enough to
 * identify someone and see their stay count, with no urgency score or
 * triage status. Urgency belongs to a specific clinical episode (an
 * admission, or a waitlist request for a specimen) — it isn't a
 * permanent label on the person, and showing it on what's really just
 * an identity lookup made every patient look like they were being
 * triaged just by existing in the registry.
 */
public class PatientSummary {

    private final Long patientId;
    private final String name;
    private final String phoneNumber;
    private final String bloodType;
    private final String hlaMarkers;
    private final long totalStays;

    public PatientSummary(Long patientId, String name, String phoneNumber, String bloodType,
                           String hlaMarkers, long totalStays) {
        this.patientId = patientId;
        this.name = name;
        this.phoneNumber = phoneNumber;
        this.bloodType = bloodType;
        this.hlaMarkers = hlaMarkers;
        this.totalStays = totalStays;
    }

    public Long getPatientId() { return patientId; }
    public String getName() { return name; }
    public String getPhoneNumber() { return phoneNumber; }
    public String getBloodType() { return bloodType; }
    public String getHlaMarkers() { return hlaMarkers; }
    public long getTotalStays() { return totalStays; }
}
