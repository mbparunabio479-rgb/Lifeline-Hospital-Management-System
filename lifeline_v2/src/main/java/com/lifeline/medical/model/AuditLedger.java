package com.lifeline.medical.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

// Read-only from the application side: every row here is written by the
// trg_inventory_status_audit trigger in MySQL, never by application code.
// This is what makes the trail tamper-evident — Java cannot forge entries.
@Entity
@Table(name = "audit_ledger")
public class AuditLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @Column(name = "action_performed", nullable = false, length = 50)
    private String actionPerformed;

    @Column(name = "previous_status", length = 20)
    private String previousStatus;

    @Column(name = "new_status", nullable = false, length = 20)
    private String newStatus;

    @Column(name = "changed_by_user", nullable = false, length = 100)
    private String changedByUser;

    @Column(name = "timestamp")
    private LocalDateTime timestamp;

    @Column(name = "payload_hash", nullable = false, length = 64)
    private String payloadHash;

    public AuditLedger() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }

    public String getActionPerformed() { return actionPerformed; }
    public void setActionPerformed(String actionPerformed) { this.actionPerformed = actionPerformed; }

    public String getPreviousStatus() { return previousStatus; }
    public void setPreviousStatus(String previousStatus) { this.previousStatus = previousStatus; }

    public String getNewStatus() { return newStatus; }
    public void setNewStatus(String newStatus) { this.newStatus = newStatus; }

    public String getChangedByUser() { return changedByUser; }
    public void setChangedByUser(String changedByUser) { this.changedByUser = changedByUser; }

    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }

    public String getPayloadHash() { return payloadHash; }
    public void setPayloadHash(String payloadHash) { this.payloadHash = payloadHash; }
}
