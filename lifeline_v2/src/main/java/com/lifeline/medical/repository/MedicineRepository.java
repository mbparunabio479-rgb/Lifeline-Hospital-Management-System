package com.lifeline.medical.repository;

import com.lifeline.medical.model.Medicine;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MedicineRepository extends JpaRepository<Medicine, Long> {
    List<Medicine> findByHospitalId(Long hospitalId);
}
