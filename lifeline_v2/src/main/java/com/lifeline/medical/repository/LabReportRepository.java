package com.lifeline.medical.repository;

import com.lifeline.medical.model.LabReport;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface LabReportRepository extends JpaRepository<LabReport, Long> {
    Optional<LabReport> findByTestRequestId(Long testRequestId);
}
