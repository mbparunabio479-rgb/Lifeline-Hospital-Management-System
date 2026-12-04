package com.lifeline.medical.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One row per (specimen, compatible candidate) pair, fanned out the
 * moment a specimen is registered as AVAILABLE. The candidate is either
 * an active admission OR a standing waitlist request — exactly one of
 * admissionId / recipientRequestId is set, mirroring how
 * engine.RecipientCandidate distinguishes the two sources.
 */
@Entity
@Table(name = "match_notifications")
public class MatchNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @Column(name = "admission_id")
    private Long admissionId;

    @Column(name = "recipient_request_id")
    private Long recipientRequestId;

    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;

    @Column(name = "priority_score", nullable = false)
    private Double priorityScore;

    // Stored as plain string; matches the DB-side ENUM('PENDING','CLAIMED','CLOSED')
    @Column(nullable = false)
    private String status;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    public MatchNotification() {}

    /** Constructs a notification for either source — pass null for whichever ID doesn't apply. */
    public MatchNotification(Long itemId, Long admissionId, Long recipientRequestId, Long hospitalId,
                              Double priorityScore, String status) {
        this.itemId = itemId;
        this.admissionId = admissionId;
        this.recipientRequestId = recipientRequestId;
        this.hospitalId = hospitalId;
        this.priorityScore = priorityScore;
        this.status = status;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }

    public Long getAdmissionId() { return admissionId; }
    public void setAdmissionId(Long admissionId) { this.admissionId = admissionId; }

    public Long getRecipientRequestId() { return recipientRequestId; }
    public void setRecipientRequestId(Long recipientRequestId) { this.recipientRequestId = recipientRequestId; }

    public Long getHospitalId() { return hospitalId; }
    public void setHospitalId(Long hospitalId) { this.hospitalId = hospitalId; }

    public Double getPriorityScore() { return priorityScore; }
    public void setPriorityScore(Double priorityScore) { this.priorityScore = priorityScore; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
