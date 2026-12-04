package com.lifeline.medical.model;

import jakarta.persistence.*;

@Entity
@Table(name = "beds")
public class Bed {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ward_id", nullable = false)
    private Long wardId;

    @Column(name = "bed_label", nullable = false)
    private String bedLabel;

    // Stored as plain string; matches ENUM('AVAILABLE','OCCUPIED','MAINTENANCE')
    @Column(nullable = false)
    private String status;

    public Bed() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getWardId() { return wardId; }
    public void setWardId(Long wardId) { this.wardId = wardId; }

    public String getBedLabel() { return bedLabel; }
    public void setBedLabel(String bedLabel) { this.bedLabel = bedLabel; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
