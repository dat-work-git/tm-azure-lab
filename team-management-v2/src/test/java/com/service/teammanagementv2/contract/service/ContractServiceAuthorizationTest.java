package com.service.teammanagementv2.contract.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.api.PageResponse;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.domain.ContractStatus;
import com.service.teammanagementv2.contract.domain.DepositType;
import com.service.teammanagementv2.contract.dto.ContractResponse;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ContractServiceAuthorizationTest {

    @Test
    void missingOwnerSearchKeywordIsBoundAsAnEmptyString() {
        ContractRepository contracts = mock(ContractRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        when(users.findContractOwnerOptions(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service(contracts, users).listContractOwnerOptions(
                new CurrentUser(1L, "system", UserRole.SYSTEM_ADMIN, null), null, 0, 20);

        verify(users).findContractOwnerOptions(eq(UserStatus.ACTIVE),
                eq(List.of(UserRole.USER, UserRole.LEADER)), eq(UserRole.ADMIN),
                isNull(), isNull(), eq(""), any(Pageable.class));
    }

    @Test
    void leaderOwnerFilterDoesNotLookUpForeignOrUnknownUsers() {
        ContractRepository contracts = mock(ContractRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        when(contracts.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(invocation -> new PageImpl<>(List.of(), (Pageable) invocation.getArgument(1), 0));
        ContractService service = service(contracts, users);
        CurrentUser leader = new CurrentUser(2L, "leader", UserRole.LEADER, 1L);

        PageResponse<ContractResponse> existingForeignUser = service.list(leader, null, 0, 20,
                null, null, null, 6L, "closedDate,desc", null, null);
        PageResponse<ContractResponse> unknownUser = service.list(leader, null, 0, 20,
                null, null, null, 999999L, "closedDate,desc", null, null);

        assertThat(existingForeignUser.getTotalElements()).isZero();
        assertThat(unknownUser.getTotalElements()).isZero();
        verify(users, never()).findById(anyLong());
    }

    @Test
    void leaderCannotReadForeignContractAndGetsSameNotFoundCodeAsUnknownId() {
        ContractRepository contracts = mock(ContractRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Team foreignTeam = new Team("T2", "Team 2", "test");
        UserAccount foreignOwner = new UserAccount(foreignTeam, "member", "hash", "Member", null, null, UserRole.USER);
        Contract foreignContract = contract(foreignOwner, foreignTeam);
        when(contracts.findById(15L)).thenReturn(Optional.of(foreignContract));
        when(contracts.findById(999999L)).thenReturn(Optional.empty());
        ContractService service = service(contracts, users);
        CurrentUser leader = new CurrentUser(2L, "leader", UserRole.LEADER, 1L);

        assertThatThrownBy(() -> service.get(leader, 15L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONTRACT_NOT_FOUND);
        assertThatThrownBy(() -> service.get(leader, 999999L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONTRACT_NOT_FOUND);
    }

    @Test
    void leaderCanReadOwnHistoricalContractFromPreviousTeam() {
        ContractRepository contracts = mock(ContractRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);
        Team historicalTeam = new Team("T1", "Team 1", "test");
        Team currentTeam = new Team("T2", "Team 2", "test");
        UserAccount owner = new UserAccount(currentTeam, "member", "hash", "Member", null, null, UserRole.USER);
        ReflectionTestUtils.setField(owner, "id", 6L);
        Contract historicalContract = contract(owner, historicalTeam);
        when(contracts.findById(14L)).thenReturn(Optional.of(historicalContract));

        ContractResponse result = service(contracts, users).get(
                new CurrentUser(2L, "leader", UserRole.LEADER, 1L), 14L);

        assertThat(result.getOwnerUserId()).isEqualTo(6L);
        assertThat(result.getTeamId()).isEqualTo(1L);
    }

    @Test
    void leaderWithoutTeamCannotListContracts() {
        ContractRepository contracts = mock(ContractRepository.class);
        UserAccountRepository users = mock(UserAccountRepository.class);

        assertThatThrownBy(() -> service(contracts, users).list(
                new CurrentUser(2L, "leader", UserRole.LEADER, null), ContractStatus.ACTIVE, 0, 20))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.TEAM_NOT_FOUND);
        verify(contracts, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    private ContractService service(ContractRepository contracts, UserAccountRepository users) {
        return new ContractService(contracts, users, new RevenueCalculator(), mock(AuditService.class));
    }

    private Contract contract(UserAccount owner, Team snapshotTeam) {
        UserAccount creator = new UserAccount(snapshotTeam, "leader", "hash", "Leader", null, null, UserRole.LEADER);
        ReflectionTestUtils.setField(snapshotTeam, "id", "T1".equals(snapshotTeam.getCode()) ? 1L : 2L);
        ReflectionTestUtils.setField(owner, "id", 6L);
        return new Contract(owner, snapshotTeam, creator, "test address", LocalDate.of(2026, 9, 15), null,
                BigDecimal.valueOf(1_000_000), DepositType.MONTH, BigDecimal.ONE, 12,
                "test", null, BigDecimal.TEN, BigDecimal.ZERO);
    }
}
