package com.lifeline.medical.repository;

import com.lifeline.medical.model.AuditLedger;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AuditLedgerRepository extends JpaRepository<AuditLedger, Long> {

    // Most recent chain-of-custody entries first, for the live ledger feed
    List<AuditLedger> findTop20ByOrderByTimestampDesc();
}
