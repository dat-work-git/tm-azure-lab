package com.service.teammanagementv2.schedule.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.referencecache.ReferenceDataCacheService;
import com.service.teammanagementv2.schedule.domain.ScheduleWeek;
import com.service.teammanagementv2.schedule.domain.ScheduleEntry;
import com.service.teammanagementv2.schedule.domain.ShiftDefinition;
import com.service.teammanagementv2.schedule.dto.ScheduleAddEntryRequest;
import com.service.teammanagementv2.schedule.dto.ScheduleEntryOffRequest;
import com.service.teammanagementv2.schedule.dto.ScheduleResponse;
import com.service.teammanagementv2.schedule.repository.ScheduleWeekRepository;
import com.service.teammanagementv2.schedule.repository.ShiftDefinitionRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;

class ScheduleServiceTest {

    @Test
    void addMinePreservesExistingEntriesAndSkipsAlreadyRegisteredShift() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Team team = new Team("T1", "Team 1", "test");
        UserAccount user = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(user, "id", 5L);
        LocalDate monday = LocalDate.of(2026, 9, 21);
        ShiftDefinition morning = shift(1L, "MORNING");
        ShiftDefinition afternoon = shift(2L, "AFTERNOON");
        ScheduleWeek week = new ScheduleWeek(user, team, monday);
        week.addEntries(List.of(new ScheduleEntry(afternoon, monday, "keep this")));
        when(users.findByIdForScheduleUpdate(5L)).thenReturn(Optional.of(user));
        when(shifts.countByActiveTrue()).thenReturn(2L);
        when(shifts.findByCodeIgnoreCaseAndActiveTrue("MORNING")).thenReturn(Optional.of(morning));
        when(shifts.findByCodeIgnoreCaseAndActiveTrue("AFTERNOON")).thenReturn(Optional.of(afternoon));
        when(schedules.findByUserIdAndWeekStartForUpdate(5L, monday)).thenReturn(Optional.of(week));
        when(schedules.saveAndFlush(any(ScheduleWeek.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ScheduleService service = new ScheduleService(schedules, shifts, users, mock(ReferenceDataCacheService.class), registrationWindow());
        ScheduleAddEntryRequest first = addEntry(monday, "MORNING");
        ScheduleAddEntryRequest duplicate = addEntry(monday, "AFTERNOON");

        var result = service.addMine(new CurrentUser(5L, "member", UserRole.USER, 1L), monday,
                List.of(first, duplicate));

        assertThat(result.getAddedCount()).isEqualTo(1);
        assertThat(result.getAlreadyRegisteredCount()).isEqualTo(1);
        assertThat(week.getEntries()).hasSize(2);
        assertThat(week.getEntries()).anySatisfy(entry -> {
            assertThat(entry.getShiftDefinition().getId()).isEqualTo(2L);
            assertThat(entry.getNote()).isEqualTo("keep this");
        });
        verify(schedules).saveAndFlush(week);
    }

    @Test
    void addMineIsIdempotentWhenAllRequestedShiftsAlreadyExist() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Team team = new Team("T1", "Team 1", "test");
        UserAccount user = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(user, "id", 5L);
        LocalDate monday = LocalDate.of(2026, 9, 21);
        ShiftDefinition morning = shift(1L, "MORNING");
        ScheduleWeek week = new ScheduleWeek(user, team, monday);
        week.addEntries(List.of(new ScheduleEntry(morning, monday, null)));
        when(users.findByIdForScheduleUpdate(5L)).thenReturn(Optional.of(user));
        when(shifts.countByActiveTrue()).thenReturn(2L);
        when(shifts.findByCodeIgnoreCaseAndActiveTrue("MORNING")).thenReturn(Optional.of(morning));
        when(schedules.findByUserIdAndWeekStartForUpdate(5L, monday)).thenReturn(Optional.of(week));
        ScheduleService service = new ScheduleService(schedules, shifts, users, mock(ReferenceDataCacheService.class), registrationWindow());

        var result = service.addMine(new CurrentUser(5L, "member", UserRole.USER, 1L), monday,
                List.of(addEntry(monday, "MORNING")));

        assertThat(result.getAddedCount()).isZero();
        assertThat(result.getAlreadyRegisteredCount()).isEqualTo(1);
        verify(schedules, never()).saveAndFlush(any(ScheduleWeek.class));
    }

    @Test
    void adminWithoutTeamCanRegisterTheirOwnSchedule() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserAccount admin = new UserAccount(null, "admin", "hash", "Admin", null, null, UserRole.ADMIN);
        ReflectionTestUtils.setField(admin, "id", 1L);
        LocalDate monday = LocalDate.of(2026, 9, 21);
        ShiftDefinition morning = shift(1L, "MORNING");
        when(users.findByIdForScheduleUpdate(1L)).thenReturn(Optional.of(admin));
        when(shifts.countByActiveTrue()).thenReturn(2L);
        when(shifts.findByCodeIgnoreCaseAndActiveTrue("MORNING")).thenReturn(Optional.of(morning));
        when(schedules.findByUserIdAndWeekStartForUpdate(1L, monday)).thenReturn(Optional.empty());
        when(schedules.saveAndFlush(any(ScheduleWeek.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ScheduleService service = new ScheduleService(schedules, shifts, users,
                mock(ReferenceDataCacheService.class), registrationWindow());

        var result = service.addMine(new CurrentUser(1L, "admin", UserRole.ADMIN, null), monday,
                List.of(addEntry(monday, "MORNING")));

        assertThat(result.getAddedCount()).isEqualTo(1);
        verify(schedules).saveAndFlush(org.mockito.ArgumentMatchers.argThat(saved -> saved.getTeam() == null));
    }

    @Test
    void nonAdminWithoutTeamCannotRegisterSchedule() {
        UserAccountRepository users = mock(UserAccountRepository.class);
        UserAccount user = new UserAccount(null, "user", "hash", "User", null, null, UserRole.USER);
        when(users.findByIdForScheduleUpdate(1L)).thenReturn(Optional.of(user));
        ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
        when(shifts.countByActiveTrue()).thenReturn(2L);
        ScheduleService service = new ScheduleService(mock(ScheduleWeekRepository.class),
                shifts, users,
                mock(ReferenceDataCacheService.class), registrationWindow());

        assertThatThrownBy(() -> service.addMine(new CurrentUser(1L, "user", UserRole.USER, null),
                LocalDate.of(2026, 9, 21), List.of(addEntry(LocalDate.of(2026, 9, 21), "MORNING"))))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
    }

    @Test
    void adminCanMarkOnlyAnExistingRegisteredShiftOffWithExpectedVersion() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        ShiftDefinitionRepository shifts = mock(ShiftDefinitionRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Team team = new Team("T1", "Team 1", "test");
        UserAccount member = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(member, "id", 5L);
        LocalDate monday = LocalDate.of(2026, 9, 21);
        ShiftDefinition morning = shift(1L, "MORNING");
        when(morning.getName()).thenReturn("Buổi sáng");
        ScheduleWeek week = new ScheduleWeek(member, team, monday);
        ReflectionTestUtils.setField(week, "id", 20L);
        ReflectionTestUtils.setField(week, "version", 3L);
        ScheduleEntry entry = new ScheduleEntry(morning, monday, null);
        ReflectionTestUtils.setField(entry, "id", 77L);
        week.addEntries(List.of(entry));
        when(schedules.findByIdForOffUpdate(77L)).thenReturn(Optional.of(week));
        when(schedules.saveAndFlush(week)).thenReturn(week);
        ScheduleEntryOffRequest request = new ScheduleEntryOffRequest();
        request.setOff(true);
        request.setExpectedVersion(3L);
        ScheduleService service = new ScheduleService(schedules, shifts, users,
                mock(ReferenceDataCacheService.class), registrationWindow());

        ScheduleResponse response = service.markEntryOff(new CurrentUser(9L, "admin", UserRole.ADMIN, null), 77L, request);

        assertThat(response.getEntries()).singleElement().satisfies(result -> {
            assertThat(result.isOff()).isTrue();
            assertThat(result.getOffChangedByUserId()).isEqualTo(9L);
            assertThat(result.getOffChangedAt()).isNotNull();
        });
        verify(schedules).saveAndFlush(week);
    }

    @Test
    void systemAdminCanMarkScheduleEntryOff() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        Team team = new Team("T1", "Team 1", "test");
        UserAccount member = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(member, "id", 5L);
        LocalDate monday = LocalDate.of(2026, 9, 21);
        ScheduleWeek week = new ScheduleWeek(member, team, monday);
        ReflectionTestUtils.setField(week, "id", 20L);
        ReflectionTestUtils.setField(week, "version", 3L);
        ScheduleEntry entry = new ScheduleEntry(shift(1L, "MORNING"), monday, null);
        ReflectionTestUtils.setField(entry, "id", 77L);
        week.addEntries(List.of(entry));
        when(schedules.findByIdForOffUpdate(77L)).thenReturn(Optional.of(week));
        when(schedules.saveAndFlush(week)).thenReturn(week);
        ScheduleEntryOffRequest request = new ScheduleEntryOffRequest();
        request.setOff(true);
        request.setExpectedVersion(3L);
        ScheduleService service = new ScheduleService(schedules, mock(ShiftDefinitionRepository.class),
                mock(UserAccountRepository.class), mock(ReferenceDataCacheService.class), registrationWindow());

        ScheduleResponse response = service.markEntryOff(
                new CurrentUser(1L, "system-admin", UserRole.SYSTEM_ADMIN, null), 77L, request);

        assertThat(response.getEntries()).singleElement().satisfies(result -> {
            assertThat(result.isOff()).isTrue();
            assertThat(result.getOffChangedByUserId()).isEqualTo(1L);
        });
        verify(schedules).saveAndFlush(week);
    }

    @Test
    void leaderCannotMarkScheduleEntryOff() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        ScheduleService service = new ScheduleService(schedules, mock(ShiftDefinitionRepository.class),
                mock(UserAccountRepository.class), mock(ReferenceDataCacheService.class), registrationWindow());
        ScheduleEntryOffRequest request = new ScheduleEntryOffRequest();
        request.setOff(true);
        request.setExpectedVersion(1L);

        assertThatThrownBy(() -> service.markEntryOff(new CurrentUser(2L, "leader", UserRole.LEADER, 10L), 77L, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        verify(schedules, never()).findByIdForOffUpdate(any());
    }

    @Test
    void adminCannotMarkOffWithStaleScheduleVersion() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        Team team = new Team("T1", "Team 1", "test");
        UserAccount member = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(member, "id", 5L);
        ScheduleWeek week = new ScheduleWeek(member, team, LocalDate.of(2026, 9, 21));
        ReflectionTestUtils.setField(week, "id", 20L);
        ReflectionTestUtils.setField(week, "version", 3L);
        ScheduleEntry entry = new ScheduleEntry(shift(1L, "MORNING"), LocalDate.of(2026, 9, 21), null);
        ReflectionTestUtils.setField(entry, "id", 77L);
        week.addEntries(List.of(entry));
        when(schedules.findByIdForOffUpdate(77L)).thenReturn(Optional.of(week));
        ScheduleEntryOffRequest request = new ScheduleEntryOffRequest();
        request.setOff(true);
        request.setExpectedVersion(2L);
        ScheduleService service = new ScheduleService(schedules, mock(ShiftDefinitionRepository.class),
                mock(UserAccountRepository.class), mock(ReferenceDataCacheService.class), registrationWindow());

        assertThatThrownBy(() -> service.markEntryOff(new CurrentUser(9L, "admin", UserRole.ADMIN, null), 77L, request))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DATA_STALE_VERSION);
        verify(schedules, never()).saveAndFlush(any(ScheduleWeek.class));
    }

    @Test
    void userCanReadSchedulesWithinOwnTeam() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        when(schedules.findByTeamIdAndWeekStart(eq(10L), any())).thenReturn(List.of());
        ScheduleService service = new ScheduleService(schedules, mock(ShiftDefinitionRepository.class),
                mock(UserAccountRepository.class), mock(ReferenceDataCacheService.class), registrationWindow());

        var result = service.summary(new CurrentUser(2L, "member", UserRole.USER, 10L), null,
                LocalDate.of(2026, 9, 14));

        assertThat(result.getTeamId()).isEqualTo(10L);
        assertThat(result.getSchedules()).isEmpty();
    }

    @Test
    void leaderCannotDistinguishForeignScheduleOwnerFromUnknownUser() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Team foreignTeam = new Team("T2", "Team 2", "test");
        ReflectionTestUtils.setField(foreignTeam, "id", 2L);
        UserAccount foreignUser = new UserAccount(foreignTeam, "member", "hash", "Member", null, null, UserRole.USER);
        when(users.findById(6L)).thenReturn(Optional.of(foreignUser));
        when(users.findById(999999L)).thenReturn(Optional.empty());
        ScheduleService service = new ScheduleService(schedules, mock(ShiftDefinitionRepository.class), users,
                mock(ReferenceDataCacheService.class), registrationWindow());
        CurrentUser leader = new CurrentUser(2L, "leader", UserRole.LEADER, 1L);
        LocalDate weekStart = LocalDate.of(2026, 9, 21);

        assertThatThrownBy(() -> service.get(leader, 6L, weekStart))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.USER_NOT_FOUND);
        assertThatThrownBy(() -> service.get(leader, 999999L, weekStart))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.USER_NOT_FOUND);
    }

    @Test
    void leaderCanStillReadScheduleCapturedByTheirTeamAfterMemberTransfers() {
        ScheduleWeekRepository schedules = mock(ScheduleWeekRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Team historicalTeam = new Team("T1", "Team 1", "test");
        Team currentTeam = new Team("T2", "Team 2", "test");
        ReflectionTestUtils.setField(historicalTeam, "id", 1L);
        UserAccount transferredUser = new UserAccount(currentTeam, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(transferredUser, "id", 6L);
        LocalDate weekStart = LocalDate.of(2026, 9, 21);
        ScheduleWeek historicalSchedule = new ScheduleWeek(transferredUser, historicalTeam, weekStart);
        when(users.findById(6L)).thenReturn(Optional.of(transferredUser));
        when(schedules.findByUserIdAndWeekStart(6L, weekStart)).thenReturn(Optional.of(historicalSchedule));
        ScheduleService service = new ScheduleService(schedules, mock(ShiftDefinitionRepository.class), users,
                mock(ReferenceDataCacheService.class), registrationWindow());

        var result = service.get(new CurrentUser(2L, "leader", UserRole.LEADER, 1L), 6L, weekStart);

        assertThat(result.getTeamId()).isEqualTo(1L);
        assertThat(result.getUserId()).isEqualTo(6L);
    }

    private ScheduleAddEntryRequest addEntry(LocalDate date, String shiftCode) {
        ScheduleAddEntryRequest entry = new ScheduleAddEntryRequest();
        entry.setWorkDate(date);
        entry.setShiftCode(shiftCode);
        return entry;
    }

    private ScheduleRegistrationWindowPolicy registrationWindow() {
        return new ScheduleRegistrationWindowPolicy(
                Clock.fixed(Instant.parse("2026-09-20T03:00:00Z"), ZoneOffset.UTC));
    }

    private ShiftDefinition shift(Long id, String code) {
        ShiftDefinition shift = mock(ShiftDefinition.class);
        when(shift.getId()).thenReturn(id);
        when(shift.getCode()).thenReturn(code);
        return shift;
    }
}
