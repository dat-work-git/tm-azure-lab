package com.service.teammanagementv2.dashboard.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.domain.ContractStatus;
import com.service.teammanagementv2.contract.domain.DepositType;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.dashboard.dto.TeamRevenueResponse;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TeamRevenueServiceTest {
    private final ContractRepository contracts = mock(ContractRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final CurrentUser admin = new CurrentUser(1L, "admin", UserRole.ADMIN, null);
    private final LocalDate start = LocalDate.of(2026,10,6);
    private final LocalDate lastDay = LocalDate.of(2026,11,5);
    private final TeamRevenueService service = serviceAt("2026-10-26T00:00:00Z");

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"ADMIN", "SYSTEM_ADMIN"})
    void adminsSeeAllTeamsIncludingZeroRevenueAndExactTotals(UserRole role) {
        Team one = team(1L), two = team(2L), empty = team(3L), inactive = team(4L);
        inactive.changeStatus("INACTIVE");
        UserAccount movedOwner = user(7L, two, UserRole.USER);
        UserAccount leader = user(8L, two, UserRole.LEADER);
        when(teams.findAll()).thenReturn(List.of(empty,two,one,inactive));
        when(users.findByStatusAndRoleInOrderByFullNameAsc(UserStatus.ACTIVE,List.of(UserRole.LEADER))).thenReturn(List.of(leader));
        when(contracts.findAllByStatusAndClosedDateBetween(ContractStatus.ACTIVE,start,lastDay)).thenReturn(List.of(
                contract(one,movedOwner,"10000000","0"), contract(two,leader,"20000000","0"),
                contract(inactive,leader,"1000","1000")));

        var result = service.summary(new CurrentUser(1L,"admin",role,null),start);

        assertThat(result.getPeriodEndExclusive()).isEqualTo(LocalDate.of(2026,11,6));
        assertThat(result.getTeams()).extracting(TeamRevenueResponse.TeamRow::getTeamId).containsExactly(2L,1L,3L,4L);
        assertThat(result.getTeams().get(0).getLeader().getId()).isEqualTo(8L);
        assertThat(result.getTeams().get(1).getRevenue()).isEqualTo("1000000.00");
        assertThat(result.getTeams().get(2).getRevenue()).isEqualTo("0.00");
        assertThat(result.getTeams().get(3).getContractCount()).isEqualTo(1);
        assertThat(result.getTotalContracts()).isEqualTo(3);
        assertThat(result.getTotalRevenue()).isEqualTo("3000000.00");
        assertThat(result.getTeams().stream().map(row -> new BigDecimal(row.getRevenue())).reduce(BigDecimal.ZERO,BigDecimal::add))
                .isEqualByComparingTo(result.getTotalRevenue());
        verify(contracts).findAllByStatusAndClosedDateBetween(ContractStatus.ACTIVE,start,lastDay);
    }

    @Test
    void detailsIncludeCurrentZeroRevenueMembersAndHistoricalOwnersWithoutMixingTeams() {
        Team one = team(1L), two = team(2L);
        UserAccount current = user(7L,one,UserRole.USER), moved = user(8L,two,UserRole.USER);
        when(teams.findById(1L)).thenReturn(Optional.of(one));
        when(users.findByTeamIdAndStatusAndRoleInOrderByFullNameAsc(1L,UserStatus.ACTIVE,List.of(UserRole.LEADER,UserRole.USER)))
                .thenReturn(List.of(current));
        when(contracts.findAllByTeamIdAndStatusAndClosedDateBetween(1L,ContractStatus.ACTIVE,start,lastDay))
                .thenReturn(List.of(contract(one,moved,"10000000","50000")));

        var result = service.details(admin,1L,start);

        assertThat(result.getTeam().getTeamId()).isEqualTo(1L);
        assertThat(result.getTeam().getRevenue()).isEqualTo("950000.00");
        assertThat(result.getTeam().getContractCount()).isEqualTo(1);
        assertThat(result.getMembers()).extracting(TeamRevenueResponse.MemberRow::getUserId).containsExactly(7L,8L);
        assertThat(result.getMembers().getFirst().getRevenue()).isEqualTo("0.00");
        assertThat(result.getMembers().getLast().getRevenue()).isEqualTo("950000.00");
        verify(contracts).findAllByTeamIdAndStatusAndClosedDateBetween(1L,ContractStatus.ACTIVE,start,lastDay);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"LEADER", "USER"})
    void nonAdminsCannotCallSummaryOrDetailsEvenWithForgedTeamId(UserRole role) {
        CurrentUser actor = new CurrentUser(2L,"member",role,1L);
        assertThatThrownBy(() -> service.summary(actor,start)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        assertThatThrownBy(() -> service.details(actor,2L,start)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        verifyNoInteractions(contracts,teams,users);
    }

    @Test
    void rejectsInvalidCycleBeforeQueryingAnyData() {
        assertThatThrownBy(() -> service.summary(admin,LocalDate.of(2026,10,1))).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PAYROLL_PERIOD_INVALID);
        assertThatThrownBy(() -> service.details(admin,1L,LocalDate.of(2026,10,10))).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.PAYROLL_PERIOD_INVALID);
        verifyNoInteractions(contracts,teams,users);
    }

    @Test
    void unknownTeamReturnsNotFound() {
        when(teams.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.details(admin,99L,start)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.TEAM_NOT_FOUND);
        verifyNoInteractions(contracts,users);
    }

    @Test
    void emptyDirectoryReturnsZeroTotals() {
        var result = service.summary(admin,start);
        assertThat(result.getTeams()).isEmpty();
        assertThat(result.getTotalRevenue()).isEqualTo("0.00");
        assertThat(result.getTotalContracts()).isZero();
    }

    @Test
    void defaultPeriodChangesExactlyAtMidnightVietnamOnTheSixth() {
        serviceAt("2026-11-05T16:59:59Z").summary(admin,null);
        verify(contracts).findAllByStatusAndClosedDateBetween(ContractStatus.ACTIVE,start,lastDay);
        serviceAt("2026-11-05T17:00:00Z").summary(admin,null);
        verify(contracts).findAllByStatusAndClosedDateBetween(ContractStatus.ACTIVE,LocalDate.of(2026,11,6),LocalDate.of(2026,12,5));
    }

    @Test
    void moneyIsReturnedAsDecimalStringsWithoutFloatingPointLoss() {
        var response = new TeamRevenueResponse(start,LocalDate.of(2026,11,6),0,
                new BigDecimal("9007199254740993.10"),List.of());
        assertThat(response.getTotalRevenue()).isEqualTo("9007199254740993.10");
    }

    private TeamRevenueService serviceAt(String instant) {
        return new TeamRevenueService(contracts,teams,users,new RevenueCalculator(),Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    private Team team(Long id) {
        Team team = new Team("T"+id,"Team "+id,null);
        ReflectionTestUtils.setField(team,"id",id);
        return team;
    }

    private UserAccount user(Long id, Team team, UserRole role) {
        UserAccount user = new UserAccount(team,"u"+id,"hash","User "+id,null,null,role);
        ReflectionTestUtils.setField(user,"id",id);
        return user;
    }

    private Contract contract(Team team, UserAccount owner, String price, String discount) {
        return new Contract(owner,team,owner,"Test address",start,null,new BigDecimal(price),DepositType.MONTH,
                BigDecimal.ONE,12,null,null,BigDecimal.TEN,new BigDecimal(discount));
    }
}
