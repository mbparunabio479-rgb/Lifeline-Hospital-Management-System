package com.lifeline.medical.repository;

import com.lifeline.medical.model.TransitMission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TransitMissionRepository extends JpaRepository<TransitMission, Long> {

    Optional<TransitMission> findByItemId(Long itemId);

    List<TransitMission> findByMissionStatus(String missionStatus);
}
