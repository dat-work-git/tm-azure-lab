package com.service.teammanagementv2.schedule.repository;

import com.service.teammanagementv2.schedule.domain.ShiftDefinition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ShiftDefinitionRepository extends JpaRepository<ShiftDefinition, Long> {

    List<ShiftDefinition> findByActiveTrueOrderByDisplayOrderAsc();

    @Query(value = """
            SELECT id,
                   code,
                   name,
                   to_char(start_time, 'HH24:MI:SS') AS "startTime",
                   to_char(end_time, 'HH24:MI:SS') AS "endTime"
            FROM app.shift_definitions
            WHERE active = TRUE
            ORDER BY display_order ASC
            """, nativeQuery = true)
    List<ShiftDefinitionTimeView> findActiveShiftTimeValues();

    long countByActiveTrue();

    Optional<ShiftDefinition> findByCodeIgnoreCaseAndActiveTrue(String code);
}
