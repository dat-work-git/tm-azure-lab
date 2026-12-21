package com.service.teammanagementv2.contract.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.domain.DepositType;
import com.service.teammanagementv2.contract.dto.ContractRequest;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ContractInputPolicyTest {
    private final ContractRepository contracts = mock(ContractRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final ContractService service = new ContractService(contracts, users, new RevenueCalculator(), mock(AuditService.class));
    private final CurrentUser admin = new CurrentUser(1L, "admin", UserRole.ADMIN, null);
    private final Team team = new Team("T1", "Team 1", null);
    private final UserAccount owner = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(team, "id", 10L);
        ReflectionTestUtils.setField(owner, "id", 7L);
        when(users.findById(7L)).thenReturn(Optional.of(owner));
        when(users.findById(1L)).thenReturn(Optional.of(new UserAccount(null, "admin", "hash", "Admin", null, null, UserRole.ADMIN)));
        when(contracts.saveAndFlush(any(Contract.class))).thenAnswer(invocation -> {
            Contract saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 12L);
            return saved;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "1.5", "1.50"})
    void createsSupportedMonthDepositsWithoutDiscount(String deposit) {
        var response = service.create(admin, request(deposit));
        assertThat(response.getDeposit()).isEqualByComparingTo(deposit);
        assertThat(response.getDiscountAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.getRevenue()).isEqualByComparingTo("1000000.00");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "2", "12", "1.25"})
    void rejectsOtherNewMonthDeposits(String deposit) {
        assertThatThrownBy(() -> service.create(admin, request(deposit)))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.CONTRACT_INVALID_MONTH_DEPOSIT);
    }

    @Test
    void rejectsNewMoneyDepositsButAllowsDiscounts() {
        ContractRequest money = request("1000000");
        ReflectionTestUtils.setField(money, "depositType", DepositType.MONEY);
        assertThatThrownBy(() -> service.create(admin, money)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONTRACT_INVALID_MONTH_DEPOSIT);
        ContractRequest discount = request("1");
        ReflectionTestUtils.setField(discount, "discountAmount", BigDecimal.TEN);
        assertThat(service.create(admin, discount).getRevenue()).isEqualByComparingTo("999990.00");
    }

    @Test
    void rejectsNegativeDiscount() {
        ContractRequest discount = request("1");
        ReflectionTestUtils.setField(discount, "discountAmount", new BigDecimal("-1"));
        assertThatThrownBy(() -> service.create(admin, discount)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONTRACT_INVALID_DISCOUNT);
    }

    @Test
    void editingAnOldContractPreservesLegacyDepositAndRevenueUnlessDepositExplicitlyChanges() {
        Contract existing = new Contract(owner, team, owner, "Old address", LocalDate.of(2026,10,24), null,
                new BigDecimal("10000000"), DepositType.MONTH, new BigDecimal("12"), 12, null, null,
                BigDecimal.TEN, new BigDecimal("1000"));
        ReflectionTestUtils.setField(existing, "id", 12L);
        ReflectionTestUtils.setField(existing, "version", 0L);
        when(contracts.findById(12L)).thenReturn(Optional.of(existing));
        ContractRequest request = request("12");
        ReflectionTestUtils.setField(request, "discountAmount", new BigDecimal("1000"));
        assertThat(service.update(admin, 12L, request).getRevenue()).isEqualByComparingTo("999000.00");
        ReflectionTestUtils.setField(request, "deposit", new BigDecimal("1.5"));
        assertThat(service.update(admin, 12L, request).getDeposit()).isEqualByComparingTo("1.5");
        ReflectionTestUtils.setField(request, "deposit", new BigDecimal("2"));
        assertThatThrownBy(() -> service.update(admin, 12L, request)).isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CONTRACT_INVALID_MONTH_DEPOSIT);
    }

    @Test
    void allowsChangingDiscountOnAnExistingContractAndRecalculatesRevenue() {
        Contract existing = new Contract(owner, team, owner, "Old address", LocalDate.of(2026,10,24), null,
                new BigDecimal("10000000"), DepositType.MONTH, BigDecimal.ONE, 12, null, null,
                BigDecimal.TEN, new BigDecimal("1000"));
        ReflectionTestUtils.setField(existing, "id", 12L);
        ReflectionTestUtils.setField(existing, "version", 0L);
        when(contracts.findById(12L)).thenReturn(Optional.of(existing));
        ContractRequest request = request("1");
        ReflectionTestUtils.setField(request, "discountAmount", new BigDecimal("2000"));

        assertThat(service.update(admin, 12L, request).getRevenue()).isEqualByComparingTo("998000.00");
    }

    private ContractRequest request(String deposit) {
        ContractRequest request = new ContractRequest();
        ReflectionTestUtils.setField(request, "ownerUserId", 7L);
        ReflectionTestUtils.setField(request, "expectedVersion", 0L);
        ReflectionTestUtils.setField(request, "address", "New address");
        ReflectionTestUtils.setField(request, "closedDate", LocalDate.of(2026,10,24));
        ReflectionTestUtils.setField(request, "roomPrice", new BigDecimal("10000000"));
        ReflectionTestUtils.setField(request, "commission", BigDecimal.TEN);
        ReflectionTestUtils.setField(request, "deposit", new BigDecimal(deposit));
        ReflectionTestUtils.setField(request, "contractDuration", 12);
        return request;
    }
}
