package com.lifeline.medical.repository;

import com.lifeline.medical.model.LabTestRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LabTestRequestRepository extends JpaRepository<LabTestRequest, Long> {
    List<LabTestRequest> findByStatusNot(String status);
    List<LabTestRequest> findByPatientIdOrderByRequestedAtDesc(Long patientId);
}
