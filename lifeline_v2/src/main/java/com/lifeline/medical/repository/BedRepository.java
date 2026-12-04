package com.lifeline.medical.repository;

import com.lifeline.medical.model.Bed;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BedRepository extends JpaRepository<Bed, Long> {
    List<Bed> findByWardId(Long wardId);
    List<Bed> findByStatus(String status);

    // Used by the Admission Management page to populate the "select a bed"
    // dropdown scoped to one hospital's wards only.
    List<Bed> findByWardIdInAndStatus(List<Long> wardIds, String status);
}
