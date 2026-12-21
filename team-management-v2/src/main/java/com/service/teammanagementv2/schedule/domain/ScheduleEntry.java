package com.service.teammanagementv2.schedule.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "schedule_entries", schema = "app")
public class ScheduleEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_week_id", nullable = false)
    private ScheduleWeek scheduleWeek;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shift_definition_id", nullable = false)
    private ShiftDefinition shiftDefinition;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(length = 500)
    private String note;

    @Column(name = "is_off", nullable = false)
    private boolean off;

    @Column(name = "off_changed_by_user_id")
    private Long offChangedByUserId;

    @Column(name = "off_changed_at")
    private Instant offChangedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ScheduleEntry(ShiftDefinition shiftDefinition, LocalDate workDate, String note) {
        this.shiftDefinition = shiftDefinition;
        this.workDate = workDate;
        this.note = note;
    }

    void attachTo(ScheduleWeek scheduleWeek) {
        this.scheduleWeek = scheduleWeek;
    }

    boolean belongsTo(LocalDate workDate, Long shiftDefinitionId) {
        return Objects.equals(this.workDate, workDate)
                && this.shiftDefinition != null
                && Objects.equals(this.shiftDefinition.getId(), shiftDefinitionId);
    }

    void updateNote(String note) {
        this.note = note;
    }

    boolean markOff(boolean off, Long actorUserId) {
        if (this.off == off) return false;
        this.off = off;
        this.offChangedByUserId = actorUserId;
        this.offChangedAt = Instant.now();
        return true;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
