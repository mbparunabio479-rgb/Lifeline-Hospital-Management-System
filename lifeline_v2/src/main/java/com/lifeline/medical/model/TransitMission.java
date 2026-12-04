package com.lifeline.medical.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "transit_missions")
public class TransitMission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "item_id", nullable = false, unique = true)
    private Long itemId;

    @Column(name = "courier_id", nullable = false)
    private Long courierId;

    @Column(name = "start_time")
    private LocalDateTime startTime;

    // Stored as plain string; matches ENUM('PREPARING','EN_ROUTE','DELIVERED','COMPROMISED')
    @Column(name = "mission_status", nullable = false)
    private String missionStatus;

    public TransitMission() {}

    public TransitMission(Long itemId, Long courierId, String missionStatus) {
        this.itemId = itemId;
        this.courierId = courierId;
        this.missionStatus = missionStatus;
        this.startTime = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }

    public Long getCourierId() { return courierId; }
    public void setCourierId(Long courierId) { this.courierId = courierId; }

    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }

    public String getMissionStatus() { return missionStatus; }
    public void setMissionStatus(String missionStatus) { this.missionStatus = missionStatus; }
}
