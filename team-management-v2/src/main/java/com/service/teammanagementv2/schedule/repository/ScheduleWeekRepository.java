package com.service.teammanagementv2.schedule.repository;

import com.service.teammanagementv2.schedule.domain.ScheduleWeek;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.time.LocalDate;
import java.util.Optional;
import java.util.List;

public interface ScheduleWeekRepository extends JpaRepository<ScheduleWeek, Long> {

    @EntityGraph(attributePaths = {"user", "team", "entries", "entries.shiftDefinition"})
    Optional<ScheduleWeek> findByUserIdAndWeekStart(Long userId, LocalDate weekStart);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select schedule from ScheduleWeek schedule where schedule.user.id = :userId and schedule.weekStart = :weekStart")
    Optional<ScheduleWeek> findByUserIdAndWeekStartForUpdate(
            @Param("userId") Long userId,
            @Param("weekStart") LocalDate weekStart
    );

    @EntityGraph(attributePaths = {"user", "team", "entries", "entries.shiftDefinition"})
    List<ScheduleWeek> findByTeamIdAndWeekStart(Long teamId, LocalDate weekStart);

    @EntityGraph(attributePaths = {"user", "team", "entries", "entries.shiftDefinition"})
    List<ScheduleWeek> findByTeamIsNullAndWeekStart(LocalDate weekStart);

    @EntityGraph(attributePaths = {"user", "team", "entries", "entries.shiftDefinition"})
    List<ScheduleWeek> findByWeekStart(LocalDate weekStart);

    interface TeamRegisteredCount {
        Long getTeamId();
        long getRegisteredMembers();
    }

    interface TeamDayShiftCount {
        Long getTeamId();
        LocalDate getWorkDate();
        Long getShiftDefinitionId();
        long getShiftCount();
    }

    @Query("""
            select schedule.team.id as teamId, count(distinct schedule.user.id) as registeredMembers
            from ScheduleWeek schedule join schedule.entries entry
            where schedule.weekStart = :weekStart
            group by schedule.team.id
            """)
    List<TeamRegisteredCount> countRegisteredMembersByTeam(@Param("weekStart") LocalDate weekStart);

    @Query("""
            select schedule.team.id as teamId, entry.workDate as workDate,
                   entry.shiftDefinition.id as shiftDefinitionId, count(entry.id) as shiftCount
            from ScheduleWeek schedule join schedule.entries entry
            where schedule.weekStart = :weekStart and entry.off = false
            group by schedule.team.id, entry.workDate, entry.shiftDefinition.id
            """)
    List<TeamDayShiftCount> countShiftsByTeamAndDay(@Param("weekStart") LocalDate weekStart);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select schedule from ScheduleWeek schedule join schedule.entries entry where entry.id = :id")
    Optional<ScheduleWeek> findByIdForOffUpdate(@Param("id") Long id);
}
