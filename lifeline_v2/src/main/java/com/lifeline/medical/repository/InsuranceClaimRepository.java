package com.lifeline.medical.repository;

import com.lifeline.medical.model.InsuranceClaim;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InsuranceClaimRepository extends JpaRepository<InsuranceClaim, Long> {
    List<InsuranceClaim> findByStatus(String status);
    List<InsuranceClaim> findByPolicyId(Long policyId);
}
