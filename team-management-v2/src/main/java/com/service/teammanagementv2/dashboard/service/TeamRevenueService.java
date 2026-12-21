package com.service.teammanagementv2.dashboard.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.domain.ContractStatus;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.dashboard.dto.TeamRevenueResponse;
import com.service.teammanagementv2.payroll.service.PayrollPeriodPolicy;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.dto.UserSummaryResponse;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class TeamRevenueService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private final ContractRepository contracts;
    private final TeamRepository teams;
    private final UserAccountRepository users;
    private final RevenueCalculator calculator;
    private final Clock clock;

    public TeamRevenueService(ContractRepository contracts, TeamRepository teams, UserAccountRepository users,
                              RevenueCalculator calculator, Clock clock) {
        this.contracts = contracts; this.teams = teams; this.users = users; this.calculator = calculator; this.clock = clock;
    }

    public TeamRevenueResponse summary(CurrentUser actor, LocalDate requestedStart) {
        requireAdmin(actor);
        LocalDate start = periodStart(requestedStart);
        LocalDate end = PayrollPeriodPolicy.endExclusive(start);
        List<Contract> source = contracts.findAllByStatusAndClosedDateBetween(ContractStatus.ACTIVE, start, end.minusDays(1));
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
        Map<Long, Long> counts = new LinkedHashMap<>();
        for (Contract contract : source) {
            // Attribute to the contract's team snapshot, not its owner's current team.
            Long teamId = contract.getTeam().getId();
            amounts.merge(teamId, revenue(contract), BigDecimal::add);
            counts.merge(teamId, 1L, Long::sum);
        }
        Map<Long, UserAccount> leaders = new LinkedHashMap<>();
        List<Team> directory = new ArrayList<>(teams.findAll());
        directory.stream().filter(team -> team.getLeader() != null)
                .forEach(team -> leaders.put(team.getId(), team.getLeader()));
        directory.sort(Comparator.<Team, BigDecimal>comparing(team -> amounts.getOrDefault(team.getId(), ZERO), Comparator.reverseOrder())
                .thenComparing(Team::getName).thenComparing(Team::getId));
        List<TeamRevenueResponse.TeamRow> rows = directory.stream().map(team -> row(team, leaders.get(team.getId()),
                counts.getOrDefault(team.getId(), 0L), amounts.getOrDefault(team.getId(), ZERO))).toList();
        // Totals come from exactly the same rows, with decimal arithmetic only on the server.
        BigDecimal total = directory.stream().map(team -> amounts.getOrDefault(team.getId(), ZERO)).reduce(ZERO, BigDecimal::add);
        long totalCount = rows.stream().mapToLong(TeamRevenueResponse.TeamRow::getContractCount).sum();
        return new TeamRevenueResponse(start, end, totalCount, total, rows);
    }

    public TeamRevenueResponse.Details details(CurrentUser actor, Long teamId, LocalDate requestedStart) {
        requireAdmin(actor);
        LocalDate start = periodStart(requestedStart);
        LocalDate end = PayrollPeriodPolicy.endExclusive(start);
        Team team = teams.findById(teamId).orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_FOUND));
        List<Contract> source = contracts.findAllByTeamIdAndStatusAndClosedDateBetween(teamId, ContractStatus.ACTIVE, start, end.minusDays(1));
        Map<Long, UserAccount> members = new LinkedHashMap<>();
        users.findByTeamIdAndStatusAndRoleInOrderByFullNameAsc(teamId, UserStatus.ACTIVE,
                        List.of(UserRole.LEADER, UserRole.USER, UserRole.ADMIN))
                .forEach(user -> members.put(user.getId(), user));
        Map<Long, BigDecimal> amounts = new LinkedHashMap<>();
        Map<Long, Long> counts = new LinkedHashMap<>();
        BigDecimal total = ZERO;
        for (Contract contract : source) {
            UserAccount owner = contract.getOwner();
            members.putIfAbsent(owner.getId(), owner);
            BigDecimal amount = revenue(contract);
            total = total.add(amount);
            amounts.merge(owner.getId(), amount, BigDecimal::add);
            counts.merge(owner.getId(), 1L, Long::sum);
        }
        List<TeamRevenueResponse.MemberRow> rows = members.values().stream()
                .sorted(Comparator.comparing(UserAccount::getFullName).thenComparing(UserAccount::getId))
                .map(user -> new TeamRevenueResponse.MemberRow(user.getId(), user.getFullName(),
                        counts.getOrDefault(user.getId(), 0L), amounts.getOrDefault(user.getId(), ZERO))).toList();
        UserAccount leader = team.getLeader();
        return new TeamRevenueResponse.Details(start, end, row(team, leader, source.size(), total), rows);
    }

    private LocalDate periodStart(LocalDate requestedStart) {
        LocalDate start = requestedStart == null
                ? PayrollPeriodPolicy.startFor(LocalDate.now(clock.withZone(PayrollPeriodPolicy.BUSINESS_ZONE))) : requestedStart;
        if (start.getDayOfMonth() != 6) throw new BusinessException(ErrorCode.PAYROLL_PERIOD_INVALID);
        return start;
    }

    private BigDecimal revenue(Contract contract) {
        return calculator.calculate(contract.getRoomPrice(), contract.getCommission(), contract.getDiscountAmount(), false).revenue();
    }

    private TeamRevenueResponse.TeamRow row(Team team, UserAccount leader, long count, BigDecimal amount) {
        return new TeamRevenueResponse.TeamRow(team.getId(), team.getName(), team.getStatus(),
                leader == null ? null : new UserSummaryResponse(leader), count, amount);
    }

    private static void requireAdmin(CurrentUser actor) {
        if (!actor.getRole().hasDepartmentAccess())
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
    }
}
