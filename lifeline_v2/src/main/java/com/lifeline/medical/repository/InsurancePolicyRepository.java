package com.lifeline.medical.repository;

import com.lifeline.medical.model.InsurancePolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InsurancePolicyRepository extends JpaRepository<InsurancePolicy, Long> {
    List<InsurancePolicy> findByPatientId(Long patientId);
    Optional<InsurancePolicy> findByPolicyNumber(String policyNumber);
}
