package com.service.teammanagementv2.contract.service;

import com.service.teammanagementv2.audit.domain.AuditLog;
import com.service.teammanagementv2.audit.repository.AuditLogRepository;
import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.domain.DepositType;
import com.service.teammanagementv2.contract.dto.ContractCommissionCollectionRequest;
import com.service.teammanagementv2.contract.dto.ContractNoteRequest;
import com.service.teammanagementv2.contract.dto.ContractResponse;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ContractMetadataServiceTest {

    private ContractRepository contracts;
    private UserAccountRepository users;
    private AuditLogRepository auditLogs;
    private ContractService service;
    private Team team;
    private Contract contract;

    @BeforeEach
    void setUp() {
        contracts = mock(ContractRepository.class);
        users = mock(UserAccountRepository.class);
        auditLogs = mock(AuditLogRepository.class);
        service = new ContractService(contracts, users, new RevenueCalculator(), new AuditService(auditLogs));
        team = new Team("T1", "Team 1", null);
        ReflectionTestUtils.setField(team, "id", 1L);
        UserAccount owner = account(10L, UserRole.USER);
        contract = new Contract(owner, team, owner, "53/9 Nhiêu Tứ", LocalDate.of(2026, 11, 2), null,
                new BigDecimal("4300000"), DepositType.MONTH, BigDecimal.ONE, 12,
                null, null, new BigDecimal("40"), BigDecimal.ZERO);
        ReflectionTestUtils.setField(contract, "id", 9L);
        ReflectionTestUtils.setField(contract, "version", 3L);
        when(contracts.findById(9L)).thenReturn(Optional.of(contract));
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void permittedActorCanSaveNoteAndItsBeforeAfterAudit(UserRole role) {
        CurrentUser actor = actor(role);
        ContractResponse response = service.updateNote(actor, 9L, note("  hẹn ngày 15\nGọi lại trước  ", 3L));

        assertThat(response.getNote()).isEqualTo("hẹn ngày 15\nGọi lại trước");
        assertThat(response.getRevenue()).isEqualByComparingTo("1720000");
        AuditLog audit = savedAudit();
        assertThat(audit.getActorUserId()).isEqualTo(actor.getUserId());
        assertThat(audit.getOldData()).containsKey("note");
        assertThat(audit.getOldData().get("note")).isNull();
        assertThat(audit.getNewData()).containsEntry("note", response.getNote());
    }

    @Test
    void clearingNoteStoresNullInAuditWithoutThrowing() {
        contract.updateNote("ghi chú cũ");
        ContractResponse response = service.updateNote(actor(UserRole.ADMIN), 9L, note("  ", 3L));

        assertThat(response.getNote()).isNull();
        AuditLog audit = savedAudit();
        assertThat(audit.getOldData()).containsEntry("note", "ghi chú cũ");
        assertThat(audit.getNewData()).containsKey("note");
        assertThat(audit.getNewData().get("note")).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "LEADER"})
    void noteCannotBeChangedOutsideActorScope(UserRole role) {
        CurrentUser actor = new CurrentUser(99L, "foreign", role, 2L);

        assertThatThrownBy(() -> service.updateNote(actor, 9L, note("invalid", 3L)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        assertThat(contract.getNote()).isNull();
        verifyNoInteractions(auditLogs);
        verify(contracts, never()).flush();
    }

    @Test
    void staleNoteWriteDoesNotOverwriteExistingData() {
        contract.updateNote("ghi chú mới nhất");

        assertThatThrownBy(() -> service.updateNote(actor(UserRole.ADMIN), 9L, note("cũ", 2L)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.DATA_STALE_VERSION);
        assertThat(contract.getNote()).isEqualTo("ghi chú mới nhất");
        verifyNoInteractions(auditLogs);
        verify(contracts, never()).flush();
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"SYSTEM_ADMIN", "DIRECTOR", "ADMIN"})
    void departmentActorCanCollectAndUncollectWithoutChangingRevenue(UserRole role) {
        CurrentUser actor = actor(role);
        ContractResponse collected = service.updateCommissionCollection(actor, 9L, collection(true, 3L));

        assertThat(collected.isCommissionCollected()).isTrue();
        assertThat(contract.getCommissionCollectionUpdatedBy().getId()).isEqualTo(actor.getUserId());
        assertThat(contract.getCommissionCollectionUpdatedAt()).isNotNull();
        assertThat(collected.getRevenue()).isEqualByComparingTo("1720000");
        AuditLog audit = savedAudit();
        assertThat(audit.getOldData()).containsEntry("commissionCollected", false);
        assertThat(audit.getNewData()).containsEntry("commissionCollected", true);

        ContractResponse uncollected = service.updateCommissionCollection(actor, 9L, collection(false, 3L));
        assertThat(uncollected.isCommissionCollected()).isFalse();
        assertThat(uncollected.getRevenue()).isEqualByComparingTo("1720000");
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"LEADER", "USER"})
    void teamAndPersonalActorsCannotMarkCollection(UserRole role) {
        assertThatThrownBy(() -> service.updateCommissionCollection(actor(role), 9L, collection(true, 3L)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.AUTH_FORBIDDEN);
        assertThat(contract.isCommissionCollected()).isFalse();
        verifyNoInteractions(auditLogs);
    }

    @Test
    void cancelledContractAllowsNoteButDoesNotAllowCollectionChanges() {
        CurrentUser admin = actor(UserRole.ADMIN);
        contract.cancel(account(1L, UserRole.ADMIN), Instant.now());

        assertThat(service.updateNote(admin, 9L, note("lý do hủy", 3L)).getNote()).isEqualTo("lý do hủy");
        assertThatThrownBy(() -> service.updateCommissionCollection(admin, 9L, collection(true, 3L)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.REQUEST_BAD_FORMAT);
        assertThat(contract.isCommissionCollected()).isFalse();
    }

    private CurrentUser actor(UserRole role) {
        long id = role == UserRole.USER ? 10L : 1L;
        account(id, role);
        return new CurrentUser(id, "actor", role, role == UserRole.LEADER || role == UserRole.USER ? 1L : null);
    }

    private UserAccount account(Long id, UserRole role) {
        UserAccount user = new UserAccount(team, "user" + id, "test-hash", "User " + id, null, null, role);
        ReflectionTestUtils.setField(user, "id", id);
        when(users.findById(id)).thenReturn(Optional.of(user));
        return user;
    }

    private ContractNoteRequest note(String value, Long version) {
        ContractNoteRequest request = new ContractNoteRequest();
        request.setNote(value);
        request.setExpectedVersion(version);
        return request;
    }

    private ContractCommissionCollectionRequest collection(boolean value, Long version) {
        ContractCommissionCollectionRequest request = new ContractCommissionCollectionRequest();
        request.setCollected(value);
        request.setExpectedVersion(version);
        return request;
    }

    private AuditLog savedAudit() {
        ArgumentCaptor<AuditLog> audit = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogs).save(audit.capture());
        return audit.getValue();
    }
}
