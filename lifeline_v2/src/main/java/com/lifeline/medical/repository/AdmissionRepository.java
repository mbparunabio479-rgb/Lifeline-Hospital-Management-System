package com.lifeline.medical.repository;

import com.lifeline.medical.model.Admission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AdmissionRepository extends JpaRepository<Admission, Long> {

    // Every currently active stay across the whole network (discharge not yet logged)
    List<Admission> findByDischargeDateIsNull();

    // The single active stay for one patient, if they currently have one
    Optional<Admission> findByPatientIdAndDischargeDateIsNull(Long patientId);

    // Full readmission history for one patient, most recent visit first —
    // this is what powers the patient detail / history page.
    List<Admission> findByPatientIdOrderByAdmissionDateDesc(Long patientId);

    // Total number of visits ever logged for one patient (discharged + active),
    // used as the "Stays: N" badge on the patient list so staff can spot
    // frequent readmissions at a glance without opening the detail page.
    long countByPatientId(Long patientId);
}
