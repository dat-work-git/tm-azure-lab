package com.service.teammanagementv2.contract.domain;

import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ContractRoleSnapshotTest {

    @Test
    void capturesOwnerRoleWhenContractIsClosed() {
        Team team = new Team("T1", "Team 1", null);
        UserAccount member = new UserAccount(team, "member", "hash", "Member", null, null, UserRole.USER);

        Contract contract = new Contract(member, team, member, "Address", LocalDate.of(2026, 9, 13), null,
                new BigDecimal("5000000"), DepositType.MONTH, BigDecimal.ONE, 12, null, null,
                new BigDecimal("10"), new BigDecimal("50000"));

        assertThat(contract.getOwnerRoleAtClose()).isEqualTo(UserRole.USER);
        assertThat(contract.getRoleSnapshotSource()).isEqualTo("CAPTURED");
    }

    @Test
    void doesNotCaptureRoleBeforeContractIsClosed() {
        Team team = new Team("T1", "Team 1", null);
        UserAccount leader = new UserAccount(team, "leader", "hash", "Leader", null, null, UserRole.LEADER);

        Contract contract = new Contract(leader, team, leader, "Address", null, null,
                new BigDecimal("5000000"), DepositType.MONTH, BigDecimal.ONE, 12, null, null,
                new BigDecimal("10"), BigDecimal.ZERO);

        assertThat(contract.getOwnerRoleAtClose()).isNull();
    }
}
