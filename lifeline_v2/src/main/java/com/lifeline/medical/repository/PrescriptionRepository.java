package com.lifeline.medical.repository;

import com.lifeline.medical.model.Prescription;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {
    List<Prescription> findByStatus(String status);
    List<Prescription> findByPatientIdOrderByPrescribedAtDesc(Long patientId);
}
