package com.service.teammanagementv2.schedule.dto;

import com.service.teammanagementv2.schedule.domain.ScheduleEntry;
import com.service.teammanagementv2.schedule.domain.ScheduleWeek;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

@Getter
public class ScheduleResponse {

    private final Long id;
    private final Long userId;
    private final String userFullName;
    private final String userAvatarUrl;
    private final Long teamId;
    private final LocalDate weekStart;
    private final Long version;
    private final List<EntryResponse> entries;

    public ScheduleResponse(ScheduleWeek scheduleWeek) {
        this.id = scheduleWeek.getId();
        this.userId = scheduleWeek.getUser().getId();
        this.userFullName = scheduleWeek.getUser().getFullName();
        this.userAvatarUrl = scheduleWeek.getUser().getAvatarUrl();
        this.teamId = scheduleWeek.getTeam() == null ? null : scheduleWeek.getTeam().getId();
        this.weekStart = scheduleWeek.getWeekStart();
        this.version = scheduleWeek.getVersion();
        this.entries = scheduleWeek.getEntries().stream().map(EntryResponse::new).toList();
    }

    public ScheduleResponse(Long userId, Long teamId, LocalDate weekStart) {
        this.id = null;
        this.userId = userId;
        this.userFullName = null;
        this.userAvatarUrl = null;
        this.teamId = teamId;
        this.weekStart = weekStart;
        this.version = null;
        this.entries = List.of();
    }

    @Getter
    public static class EntryResponse {
        private final Long id;
        private final Long shiftDefinitionId;
        private final LocalDate workDate;
        private final String note;
        private final boolean off;
        private final Long offChangedByUserId;
        private final java.time.Instant offChangedAt;

        public EntryResponse(ScheduleEntry entry) {
            this.id = entry.getId();
            this.shiftDefinitionId = entry.getShiftDefinition().getId();
            this.workDate = entry.getWorkDate();
            this.note = entry.getNote();
            this.off = entry.isOff();
            this.offChangedByUserId = entry.getOffChangedByUserId();
            this.offChangedAt = entry.getOffChangedAt();
        }
    }
}
