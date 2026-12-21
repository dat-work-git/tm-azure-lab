package com.service.teammanagementv2.schedule.domain;

import com.service.teammanagementv2.common.persistence.BaseEntity;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "schedule_weeks", schema = "app")
public class ScheduleWeek extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id")
    private Team team;

    @Column(name = "week_start", nullable = false)
    private LocalDate weekStart;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @OneToMany(mappedBy = "scheduleWeek", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ScheduleEntry> entries = new ArrayList<>();

    public ScheduleWeek(UserAccount user, Team team, LocalDate weekStart) {
        this.user = user;
        this.team = team;
        this.weekStart = weekStart;
    }

    public void synchronizeEntries(List<ScheduleEntry> desiredEntries) {
        List<ScheduleEntry> retainedEntries = new ArrayList<>(desiredEntries.size());
        for (ScheduleEntry desiredEntry : desiredEntries) {
            ScheduleEntry existingEntry = entries.stream()
                    .filter(entry -> entry.belongsTo(
                            desiredEntry.getWorkDate(),
                            desiredEntry.getShiftDefinition().getId()
                    ))
                    .findFirst()
                    .orElse(null);
            if (existingEntry == null) {
                desiredEntry.attachTo(this);
                retainedEntries.add(desiredEntry);
            } else {
                existingEntry.updateNote(desiredEntry.getNote());
                retainedEntries.add(existingEntry);
            }
        }

        entries.removeIf(entry -> !retainedEntries.contains(entry));
        retainedEntries.stream()
                .filter(entry -> !entries.contains(entry))
                .forEach(entries::add);
        submittedAt = Instant.now();
    }

    public int addEntries(List<ScheduleEntry> additions) {
        int added = 0;
        for (ScheduleEntry entry : additions) {
            boolean exists = entries.stream().anyMatch(current -> current.belongsTo(
                    entry.getWorkDate(), entry.getShiftDefinition().getId()));
            if (!exists) {
                entry.attachTo(this);
                entries.add(entry);
                added++;
            }
        }
        if (added > 0) {
            submittedAt = Instant.now();
        }
        return added;
    }

    public boolean markEntryOff(Long entryId, boolean off, Long actorUserId) {
        ScheduleEntry entry = entries.stream()
                .filter(candidate -> candidate.getId() != null && candidate.getId().equals(entryId))
                .findFirst()
                .orElse(null);
        if (entry == null) return false;
        boolean changed = entry.markOff(off, actorUserId);
        if (changed) touchUpdatedAt();
        return changed;
    }
}
