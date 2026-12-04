package com.lifeline.medical.repository;

import com.lifeline.medical.model.MedicalExpense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface MedicalExpenseRepository extends JpaRepository<MedicalExpense, Long> {

    List<MedicalExpense> findByAdmissionId(Long admissionId);

    List<MedicalExpense> findByAdmissionIdAndPaidStatus(Long admissionId, String paidStatus);

    @Query("SELECT COALESCE(SUM(m.amount), 0) FROM MedicalExpense m WHERE m.admissionId = :admissionId")
    Double sumByAdmissionId(Long admissionId);
}
