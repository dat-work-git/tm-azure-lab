package com.service.teammanagementv2.schedule.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.schedule.domain.ScheduleEntry;
import com.service.teammanagementv2.schedule.domain.ScheduleWeek;
import com.service.teammanagementv2.schedule.domain.ShiftDefinition;
import com.service.teammanagementv2.schedule.dto.ScheduleResponse;
import com.service.teammanagementv2.schedule.dto.ScheduleSummaryResponse;
import com.service.teammanagementv2.schedule.repository.ShiftDefinitionRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.TeamRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ScheduleExportServiceTest {
    private final ScheduleService scheduleService = mock(ScheduleService.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
    private final ScheduleExportService service = new ScheduleExportService(scheduleService, teams, shifts);
    private final LocalDate monday = LocalDate.of(2026, 11, 2);

    @Test
    void leaderExportIsScopedToOwnTeamEvenWhenTeamIdOmitted() throws Exception {
        Team ownTeam = team(1L, "Team 1");
        Team foreignTeam = team(2L, "Team 2");
        UserAccount user = new UserAccount(ownTeam, "leader", "hash", "Leader", null, null, UserRole.LEADER);
        ReflectionTestUtils.setField(user, "id", 3L);
        ownTeam.assignLeader(user);
        ShiftDefinition morning = mock(ShiftDefinition.class);
        when(morning.getId()).thenReturn(10L);
        when(morning.getName()).thenReturn("Buổi sáng");
        when(morning.getDisplayOrder()).thenReturn(1);
        when(morning.isActive()).thenReturn(true);
        ScheduleWeek week = new ScheduleWeek(user, ownTeam, monday);
        week.addEntries(List.of(new ScheduleEntry(morning, monday, null)));
        CurrentUser leader = new CurrentUser(3L, "leader", UserRole.LEADER, 1L);
        when(teams.existsById(1L)).thenReturn(true);
        when(teams.findAll()).thenReturn(List.of(ownTeam, foreignTeam));
        when(shifts.findAll()).thenReturn(List.of(morning));
        ScheduleSummaryResponse teamSummary = new ScheduleSummaryResponse(monday, 1L,
                List.of(new ScheduleResponse(week)));
        when(scheduleService.summary(leader, 1L, monday)).thenReturn(teamSummary);

        byte[] bytes = service.export(leader, monday, null);

        verify(scheduleService).summary(leader, 1L, monday);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(1);
            var details = workbook.getSheet("Chi tiết");
            assertThat(details.getPaneInformation()).isNull();
            assertThat(details.getRow(1).getCell(0).getStringCellValue()).contains("02/11/2026 đến 08/11/2026");
            assertThat(details.getRow(2).getCell(0).getStringCellValue()).isEqualTo("Phạm vi: Team 1");
            assertThat(details.getRow(4).getCell(0).getStringCellValue()).isEqualTo("Thành viên");
            assertThat(details.getRow(4).getCell(1).getStringCellValue()).isEqualTo("T2 02/11");
            assertThat(details.getRow(4).getLastCellNum()).isEqualTo((short) 11);
            assertThat(details.getRow(5).getCell(0).getStringCellValue()).isEqualTo("Team 1");
            assertThat(details.getRow(6).getCell(0).getStringCellValue()).isEqualTo("Leader");
            assertThat(details.getRow(6).getCell(8).getNumericCellValue()).isEqualTo(1);
            assertThat(details.getLastRowNum()).isEqualTo(6);
        }
    }

    @Test
    void allTeamsExportPutsAssignedLeadersFirstHighlightsThemAndSeparatesGroups() throws Exception {
        Team first = team(1L, "Team 1");
        Team second = team(2L, "Team 2");
        UserAccount adminLeader = user(first, 3L, "Z Admin Leader", UserRole.ADMIN);
        UserAccount firstMember = user(first, 4L, "A Member", UserRole.USER);
        UserAccount leader = user(second, 5L, "Y Leader", UserRole.LEADER);
        UserAccount secondMember = user(second, 6L, "B Member", UserRole.USER);
        first.assignLeader(adminLeader);
        second.assignLeader(leader);
        ShiftDefinition morning = morning();
        CurrentUser admin = new CurrentUser(9L, "admin", UserRole.ADMIN, null);
        ScheduleSummaryResponse all = new ScheduleSummaryResponse(monday, null,
                List.of(schedule(secondMember, second, morning), schedule(firstMember, first, morning),
                        schedule(leader, second, morning), schedule(adminLeader, first, morning)));
        when(scheduleService.summary(admin, null, monday)).thenReturn(all);
        when(teams.findAll()).thenReturn(List.of(second, first));
        when(shifts.findAll()).thenReturn(List.of(morning));

        byte[] bytes = service.export(admin, monday, null);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var details = workbook.getSheet("Chi tiết");
            assertThat(details.getRow(5).getCell(0).getStringCellValue()).isEqualTo("Team 1");
            assertThat(details.getRow(6).getCell(0).getStringCellValue()).isEqualTo("Z Admin Leader");
            assertThat(details.getRow(7).getCell(0).getStringCellValue()).isEqualTo("A Member");
            assertThat(details.getRow(8).getPhysicalNumberOfCells()).isZero();
            assertThat(details.getRow(9).getCell(0).getStringCellValue()).isEqualTo("Team 2");
            assertThat(details.getRow(10).getCell(0).getStringCellValue()).isEqualTo("Y Leader");
            assertThat(details.getRow(11).getCell(0).getStringCellValue()).isEqualTo("B Member");
            for (int column = 0; column < 11; column++) {
                var leaderStyle = details.getRow(6).getCell(column).getCellStyle();
                var memberStyle = details.getRow(7).getCell(column).getCellStyle();
                assertThat(workbook.getFontAt(leaderStyle.getFontIndex()).getBold()).isTrue();
                assertThat(leaderStyle.getFillForegroundColor()).isNotEqualTo(memberStyle.getFillForegroundColor());
            }
        }
    }

    @Test
    void offEntriesAreVisibleButExcludedFromExpectedWorkTotals() throws Exception {
        Team team = team(1L, "Team 1");
        UserAccount member = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(member, "id", 4L);
        ShiftDefinition morning = mock(ShiftDefinition.class);
        when(morning.getId()).thenReturn(10L);
        when(morning.getName()).thenReturn("Buổi sáng");
        when(morning.getDisplayOrder()).thenReturn(1);
        when(morning.isActive()).thenReturn(true);
        ScheduleEntry offEntry = new ScheduleEntry(morning, monday, null);
        ReflectionTestUtils.setField(offEntry, "id", 100L);
        ScheduleEntry workingEntry = new ScheduleEntry(morning, monday.plusDays(1), null);
        ReflectionTestUtils.setField(workingEntry, "id", 101L);
        ScheduleWeek week = new ScheduleWeek(member, team, monday);
        week.addEntries(List.of(offEntry, workingEntry));
        week.markEntryOff(100L, true, 9L);
        CurrentUser admin = new CurrentUser(9L, "admin", UserRole.ADMIN, null);
        ScheduleSummaryResponse summaryResponse = new ScheduleSummaryResponse(monday, null, List.of(new ScheduleResponse(week)));
        when(scheduleService.summary(admin, null, monday)).thenReturn(summaryResponse);
        when(teams.findAll()).thenReturn(List.of(team));
        when(shifts.findAll()).thenReturn(List.of(morning));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(service.export(admin, monday, null)))) {
            var details = workbook.getSheet("Chi tiết");
            assertThat(details.getRow(6).getCell(1).getStringCellValue()).isEqualTo("Buổi sáng (OFF)");
            assertThat(details.getRow(6).getCell(2).getStringCellValue()).isEqualTo("Buổi sáng");
            assertThat(details.getRow(6).getCell(3).getStringCellValue()).isEqualTo("OFF");
            assertThat(details.getRow(6).getCell(8).getNumericCellValue()).isEqualTo(2);
            assertThat(details.getRow(6).getCell(9).getNumericCellValue()).isEqualTo(1);
            assertThat(details.getRow(6).getCell(10).getNumericCellValue()).isEqualTo(1);
        }
    }

    @Test
    void emptyWeekIsExplainedInTheSingleDetailSheet() throws Exception {
        Team team = team(1L, "Team 1");
        CurrentUser admin = new CurrentUser(9L, "admin", UserRole.ADMIN, null);
        when(scheduleService.summary(admin, null, monday)).thenReturn(
                new ScheduleSummaryResponse(monday, null, List.of()));
        when(teams.findAll()).thenReturn(List.of(team));
        when(shifts.findAll()).thenReturn(List.of());

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(service.export(admin, monday, null)))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(1);
            assertThat(workbook.getSheet("Chi tiết").getRow(5).getCell(0).getStringCellValue())
                    .isEqualTo("Chưa có lịch nào được đăng ký trong tuần này.");
        }
    }

    @Test
    void teamlessManagementSchedulesKeepTheirOwnGroup() throws Exception {
        UserAccount adminUser = user(null, 7L, "Teamless Admin", UserRole.ADMIN);
        ShiftDefinition morning = morning();
        CurrentUser actor = new CurrentUser(1L, "system-admin", UserRole.SYSTEM_ADMIN, null);
        ScheduleSummaryResponse all = new ScheduleSummaryResponse(monday, null,
                List.of(schedule(adminUser, null, morning)));
        when(scheduleService.summary(actor, null, monday)).thenReturn(all);
        when(teams.findAll()).thenReturn(List.of());
        when(shifts.findAll()).thenReturn(List.of(morning));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(service.export(actor, monday, null)))) {
            var details = workbook.getSheet("Chi tiết");
            assertThat(details.getRow(5).getCell(0).getStringCellValue()).isEqualTo("Ban quản lý");
            assertThat(details.getRow(6).getCell(0).getStringCellValue()).isEqualTo("Teamless Admin");
        }
    }

    @Test
    void memberAndForeignTeamRequestAreRejectedBeforeReadingSchedules() {
        CurrentUser member = new CurrentUser(4L, "member", UserRole.USER, 1L);
        CurrentUser leader = new CurrentUser(3L, "leader", UserRole.LEADER, 1L);
        assertThatThrownBy(() -> service.export(member, monday, null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        assertThatThrownBy(() -> service.export(leader, monday, 2L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        verifyNoInteractions(scheduleService, teams, shifts);
    }

    private Team team(Long id, String name) {
        Team team = new Team("T" + id, name, "");
        ReflectionTestUtils.setField(team, "id", id);
        return team;
    }

    private UserAccount user(Team team, Long id, String name, UserRole role) {
        UserAccount user = new UserAccount(team, "user-" + id, "hash", name, null, null, role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private ShiftDefinition morning() {
        ShiftDefinition morning = mock(ShiftDefinition.class);
        when(morning.getId()).thenReturn(10L);
        when(morning.getName()).thenReturn("Buổi sáng");
        when(morning.getDisplayOrder()).thenReturn(1);
        return morning;
    }

    private ScheduleResponse schedule(UserAccount user, Team team, ShiftDefinition shift) {
        ScheduleWeek week = new ScheduleWeek(user, team, monday);
        week.addEntries(List.of(new ScheduleEntry(shift, monday, null)));
        return new ScheduleResponse(week);
    }
}
