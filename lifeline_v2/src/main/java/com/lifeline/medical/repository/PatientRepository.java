package com.lifeline.medical.repository;

import com.lifeline.medical.model.Patient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface PatientRepository extends JpaRepository<Patient, Long> {
    @Query("SELECT p FROM Patient p WHERE LOWER(p.name) LIKE LOWER(CONCAT('%', :query, '%')) OR p.phoneNumber LIKE CONCAT('%', :query, '%')")
    List<Patient> searchByNameOrPhone(@Param("query") String query);
}
