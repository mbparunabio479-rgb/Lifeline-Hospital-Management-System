package com.lifeline.medical.repository;

import com.lifeline.medical.model.RecipientRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RecipientRequestRepository extends JpaRepository<RecipientRequest, Long> {
    List<RecipientRequest> findByStatus(String status);
    List<RecipientRequest> findByPatientIdOrderByRegisteredAtDesc(Long patientId);
}
