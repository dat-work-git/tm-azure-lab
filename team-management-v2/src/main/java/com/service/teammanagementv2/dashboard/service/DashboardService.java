package com.service.teammanagementv2.dashboard.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.domain.ContractStatus;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.dashboard.dto.DashboardOverviewResponse;
import com.service.teammanagementv2.referencecache.ReferenceDataCacheService;
import com.service.teammanagementv2.schedule.domain.ScheduleWeek;
import com.service.teammanagementv2.schedule.dto.ShiftResponse;
import com.service.teammanagementv2.schedule.repository.ScheduleWeekRepository;
import com.service.teammanagementv2.schedule.repository.ShiftDefinitionRepository;
import com.service.teammanagementv2.team.dto.TeamResponse;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.dto.UserSummaryResponse;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ContractRepository contractRepository;
    private final TeamRepository teamRepository;
    private final UserAccountRepository userRepository;
    private final ShiftDefinitionRepository shiftRepository;
    private final ScheduleWeekRepository scheduleRepository;
    private final RevenueCalculator calculator;
    private final ReferenceDataCacheService referenceDataCacheService;

    public DashboardService(ContractRepository contractRepository, TeamRepository teamRepository,
                            UserAccountRepository userRepository, ShiftDefinitionRepository shiftRepository,
                            ScheduleWeekRepository scheduleRepository, RevenueCalculator calculator,
                            ReferenceDataCacheService referenceDataCacheService) {
        this.contractRepository = contractRepository;
        this.teamRepository = teamRepository;
        this.userRepository = userRepository;
        this.shiftRepository = shiftRepository;
        this.scheduleRepository = scheduleRepository;
        this.calculator = calculator;
        this.referenceDataCacheService = referenceDataCacheService;
    }

    @Transactional(readOnly = true)
    public DashboardOverviewResponse overview(CurrentUser actor, LocalDate from, LocalDate to) {
        return overview(actor, from, to, null);
    }

    @Transactional(readOnly = true)
    public DashboardOverviewResponse overview(CurrentUser actor, LocalDate from, LocalDate to, Long requestedTeamId) {
        LocalDate periodTo = to == null ? LocalDate.now(BUSINESS_ZONE) : to;
        LocalDate periodFrom = from == null ? periodTo.withDayOfMonth(1) : from;
        if (periodFrom.isAfter(periodTo) || ChronoUnit.DAYS.between(periodFrom, periodTo) > 365) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        long days = ChronoUnit.DAYS.between(periodFrom, periodTo) + 1;
        LocalDate previousTo = periodFrom.minusDays(1);
        LocalDate previousFrom = previousTo.minusDays(days - 1);
        Long teamId = resolveTeamFilter(actor, requestedTeamId);
        List<Contract> current = contracts(actor, periodFrom, periodTo, teamId);
        List<Contract> previous = contracts(actor, previousFrom, previousTo, teamId);
        long activeContracts = activeContracts(actor, teamId);
        BigDecimal revenue = sumRevenue(current);
        BigDecimal previousRevenue = sumRevenue(previous);
        List<UserAccount> staff = staff(actor, teamId);
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        List<ScheduleWeek> todaySchedules = schedules(actor, today.minusDays(today.getDayOfWeek().getValue() - 1), teamId);
        Set<Long> staffIds = staff.stream().map(UserAccount::getId).collect(java.util.stream.Collectors.toSet());
        Set<Long> scheduledToday = todaySchedules.stream().flatMap(item -> item.getEntries().stream()
                .filter(entry -> today.equals(entry.getWorkDate()) && !entry.isOff() && staffIds.contains(item.getUser().getId()))
                .map(entry -> item.getUser().getId())).collect(java.util.stream.Collectors.toSet());
        List<DashboardOverviewResponse.TrendPoint> trend = new ArrayList<>();
        for (LocalDate date = periodFrom; !date.isAfter(periodTo); date = date.plusDays(1)) {
            LocalDate pointDate = date;
            trend.add(new DashboardOverviewResponse.TrendPoint(pointDate,
                    sumRevenue(current.stream().filter(item -> pointDate.equals(item.getClosedDate())).toList())));
        }
        List<ShiftResponse> activeShifts = referenceDataCacheService.shiftDefinitions(() -> shiftRepository
                .findActiveShiftTimeValues().stream().map(ShiftResponse::new).toList());
        List<DashboardOverviewResponse.TodayShift> todayShifts = activeShifts.stream().map(shift -> {
            List<UserSummaryResponse> members = todaySchedules.stream().filter(item -> item.getEntries().stream()
                    .anyMatch(entry -> today.equals(entry.getWorkDate()) && !entry.isOff()
                            && entry.getShiftDefinition().getId().equals(shift.getId())))
                    .map(item -> new UserSummaryResponse(item.getUser())).toList();
            return new DashboardOverviewResponse.TodayShift(shift, members.size(), staff.size(), members);
        }).toList();
        List<DashboardOverviewResponse.TeamPerformance> teamPerformance = teamPerformance(actor, current, scheduledToday, teamId);
        return new DashboardOverviewResponse(periodFrom, periodTo, revenue, previousRevenue, current.size(), previous.size(), activeContracts,
                percent(revenue, previousRevenue), percent(BigDecimal.valueOf(current.size()), BigDecimal.valueOf(previous.size())),
                scheduledToday.size(), staff.size(), trend, todayShifts, teamPerformance);
    }

    private List<DashboardOverviewResponse.TeamPerformance> teamPerformance(CurrentUser actor,
                                                                             List<Contract> currentContracts,
                                                                             Set<Long> scheduledToday,
                                                                             Long teamId) {
        if (actor.getRole() == UserRole.USER) return List.of();
        if (actor.getRole() == UserRole.LEADER && actor.getTeamId() == null) return List.of();

        List<Team> teams = actor.getRole() == UserRole.LEADER
                ? teamRepository.findById(actor.getTeamId()).stream().toList()
                : teamId == null ? teamRepository.findAll() : teamRepository.findById(teamId).stream().toList();

        return teams.stream().map(team -> teamPerformanceRow(team, currentContracts, scheduledToday)).toList();
    }

    private DashboardOverviewResponse.TeamPerformance teamPerformanceRow(Team team,
                                                                          List<Contract> currentContracts,
                                                                          Set<Long> scheduledToday) {
        List<UserAccount> teamStaff = "ACTIVE".equals(team.getStatus())
                ? userRepository.findByTeamIdAndStatusOrderByFullNameAsc(team.getId(), UserStatus.ACTIVE).stream()
                .filter(item -> item.getRole() == UserRole.LEADER || item.getRole() == UserRole.USER
                        || item.getRole() == UserRole.ADMIN && team.getLeader() != null
                        && team.getLeader().getId().equals(item.getId())).toList()
                : List.of();
        List<Contract> teamContracts = currentContracts.stream()
                .filter(item -> item.getTeam() != null && team.getId().equals(item.getTeam().getId())).toList();
        UserAccount leader = team.getLeader();
        int scheduled = (int) teamStaff.stream().filter(item -> scheduledToday.contains(item.getId())).count();
        return new DashboardOverviewResponse.TeamPerformance(new TeamResponse(team),
                leader == null ? null : new UserSummaryResponse(leader), sumRevenue(teamContracts),
                teamContracts.size(), scheduled, teamStaff.size());
    }

    private long activeContracts(CurrentUser actor, Long teamId) {
        if (actor.getRole().hasDepartmentAccess()) {
            return teamId == null
                    ? contractRepository.countByStatus(ContractStatus.ACTIVE)
                    : contractRepository.countByTeamIdAndStatus(teamId, ContractStatus.ACTIVE);
        }
        if (actor.getRole() == UserRole.LEADER) {
            return contractRepository.countByTeamIdAndStatus(actor.getTeamId(), ContractStatus.ACTIVE);
        }
        return contractRepository.countByOwnerIdAndStatus(actor.getUserId(), ContractStatus.ACTIVE);
    }

    private List<Contract> contracts(CurrentUser actor, LocalDate from, LocalDate to, Long teamId) {
        if (actor.getRole().hasDepartmentAccess()) {
            return teamId == null
                    ? contractRepository.findAllByStatusAndClosedDateBetween(ContractStatus.ACTIVE, from, to)
                    : contractRepository.findAllByTeamIdAndStatusAndClosedDateBetween(teamId, ContractStatus.ACTIVE, from, to);
        }
        if (actor.getRole() == UserRole.LEADER) return contractRepository.findAllByTeamIdAndStatusAndClosedDateBetween(actor.getTeamId(), ContractStatus.ACTIVE, from, to);
        return contractRepository.findAllByOwnerIdAndStatusAndClosedDateBetween(actor.getUserId(), ContractStatus.ACTIVE, from, to);
    }

    private List<UserAccount> staff(CurrentUser actor, Long teamId) {
        Predicate<UserAccount> activeStaff = item -> item.getStatus() == UserStatus.ACTIVE
                && item.getTeam() != null && "ACTIVE".equals(item.getTeam().getStatus())
                && (item.getRole() == UserRole.LEADER || item.getRole() == UserRole.USER
                || item.getRole() == UserRole.ADMIN && item.getTeam().getLeader() != null
                && item.getTeam().getLeader().getId().equals(item.getId()));
        if (actor.getRole() == UserRole.USER) return userRepository.findById(actor.getUserId()).stream().filter(activeStaff).toList();
        if (actor.getRole() == UserRole.LEADER) return userRepository.findByTeamIdOrderByFullNameAsc(actor.getTeamId()).stream().filter(activeStaff).toList();
        return (teamId == null ? userRepository.findAll() : userRepository.findByTeamIdOrderByFullNameAsc(teamId))
                .stream().filter(activeStaff).toList();
    }

    private List<ScheduleWeek> schedules(CurrentUser actor, LocalDate weekStart, Long teamId) {
        if (actor.getRole() == UserRole.USER) return scheduleRepository.findByUserIdAndWeekStart(actor.getUserId(), weekStart).stream().toList();
        if (actor.getRole() == UserRole.LEADER) return scheduleRepository.findByTeamIdAndWeekStart(actor.getTeamId(), weekStart);
        return teamId == null ? scheduleRepository.findByWeekStart(weekStart) : scheduleRepository.findByTeamIdAndWeekStart(teamId, weekStart);
    }

    private Long resolveTeamFilter(CurrentUser actor, Long requestedTeamId) {
        if (actor.getRole() == UserRole.USER) {
            if (requestedTeamId != null) {
                throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
            }
            return null;
        }
        if (actor.getRole() == UserRole.LEADER) {
            if (actor.getTeamId() == null) {
                throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
            }
            if (requestedTeamId != null && !requestedTeamId.equals(actor.getTeamId())) {
                throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
            }
            return actor.getTeamId();
        }
        return requestedTeamId;
    }

    private BigDecimal sumRevenue(List<Contract> contracts) {
        return contracts.stream().map(item -> {
            if (item.getClosedDate() != null && item.getOwnerRoleAtClose() == null) {
                throw new BusinessException(ErrorCode.CONTRACT_ROLE_SNAPSHOT_MISSING);
            }
            return calculator.calculate(item.getRoomPrice(), item.getCommission(), item.getDiscountAmount(), item.getOwnerRoleAtClose() != UserRole.LEADER).revenue();
        }).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    private BigDecimal percent(BigDecimal current, BigDecimal previous) {
        if (previous.signum() == 0) return null;
        return current.subtract(previous).multiply(BigDecimal.valueOf(100)).divide(previous, 2, RoundingMode.HALF_UP);
    }
}
