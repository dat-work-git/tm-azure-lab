package com.service.teammanagementv2.schedule.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ScheduleWeekSynchronizationTest {

    @Test
    void keepsExistingRowsWhenRemovingAnotherShift() {
        ShiftDefinition morning = shift(1L);
        ShiftDefinition afternoon = shift(2L);
        LocalDate monday = LocalDate.of(2026, 9, 21);
        ScheduleWeek week = new ScheduleWeek(null, null, monday);
        ScheduleEntry oldMorning = new ScheduleEntry(morning, monday, null);
        ScheduleEntry oldAfternoon = new ScheduleEntry(afternoon, monday, null);

        week.synchronizeEntries(List.of(oldMorning, oldAfternoon));
        week.synchronizeEntries(List.of(new ScheduleEntry(afternoon, monday, "updated")));

        assertThat(week.getEntries()).containsExactly(oldAfternoon);
        assertThat(week.getEntries().get(0).getNote()).isEqualTo("updated");
    }

    @Test
    void supportsClearingAndSelectingTheSameShiftAgain() {
        ShiftDefinition morning = shift(1L);
        LocalDate monday = LocalDate.of(2026, 9, 21);
        ScheduleWeek week = new ScheduleWeek(null, null, monday);
        ScheduleEntry first = new ScheduleEntry(morning, monday, null);

        week.synchronizeEntries(List.of(first));
        week.synchronizeEntries(List.of());
        week.synchronizeEntries(List.of(new ScheduleEntry(morning, monday, null)));

        assertThat(week.getEntries()).hasSize(1);
        assertThat(week.getEntries().get(0)).isNotSameAs(first);
    }

    private ShiftDefinition shift(Long id) {
        ShiftDefinition shift = mock(ShiftDefinition.class);
        when(shift.getId()).thenReturn(id);
        return shift;
    }
}
