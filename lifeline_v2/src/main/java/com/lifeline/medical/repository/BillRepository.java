package com.lifeline.medical.repository;

import com.lifeline.medical.model.Bill;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BillRepository extends JpaRepository<Bill, Long> {
    List<Bill> findByPatientIdOrderByGeneratedAtDesc(Long patientId);
    List<Bill> findByStatusNot(String status);
}
