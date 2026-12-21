package com.service.teammanagementv2.schedule.dto;

import com.service.teammanagementv2.schedule.repository.ShiftDefinitionTimeView;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ShiftResponseTest {

    @Test
    void preservesDatabaseLocalTimeStringsWithoutApplyingTimezoneConversion() {
        ShiftDefinitionTimeView shift = mock(ShiftDefinitionTimeView.class);
        when(shift.getId()).thenReturn(1L);
        when(shift.getCode()).thenReturn("MORNING");
        when(shift.getName()).thenReturn("Buổi sáng");
        when(shift.getStartTime()).thenReturn("10:00:00");
        when(shift.getEndTime()).thenReturn("13:00:00");

        ShiftResponse response = new ShiftResponse(shift);

        assertThat(response.getStartTime()).isEqualTo("10:00:00");
        assertThat(response.getEndTime()).isEqualTo("13:00:00");
    }
}
