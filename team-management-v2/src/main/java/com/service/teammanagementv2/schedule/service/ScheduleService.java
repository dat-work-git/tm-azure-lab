package com.service.teammanagementv2.schedule.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.referencecache.ReferenceDataCacheService;
import com.service.teammanagementv2.schedule.domain.ScheduleEntry;
import com.service.teammanagementv2.schedule.domain.ScheduleWeek;
import com.service.teammanagementv2.schedule.domain.ShiftDefinition;
import com.service.teammanagementv2.schedule.dto.ScheduleEntryRequest;
import com.service.teammanagementv2.schedule.dto.ScheduleEntryOffRequest;
import com.service.teammanagementv2.schedule.dto.ScheduleAddEntryRequest;
import com.service.teammanagementv2.schedule.dto.ScheduleResponse;
import com.service.teammanagementv2.schedule.dto.ScheduleSubmitRequest;
import com.service.teammanagementv2.schedule.dto.ShiftResponse;
import com.service.teammanagementv2.schedule.dto.ScheduleSummaryResponse;
import com.service.teammanagementv2.schedule.dto.ScheduleRegistrationWindowResponse;
import com.service.teammanagementv2.schedule.repository.ScheduleWeekRepository;
import com.service.teammanagementv2.schedule.repository.ShiftDefinitionRepository;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class ScheduleService {

    private final ScheduleWeekRepository scheduleRepository;
    private final ShiftDefinitionRepository shiftRepository;
    private final UserAccountRepository userRepository;
    private final ReferenceDataCacheService referenceDataCacheService;
    private final ScheduleRegistrationWindowPolicy registrationWindowPolicy;

    public ScheduleService(
            ScheduleWeekRepository scheduleRepository,
            ShiftDefinitionRepository shiftRepository,
            UserAccountRepository userRepository,
            ReferenceDataCacheService referenceDataCacheService,
            ScheduleRegistrationWindowPolicy registrationWindowPolicy
    ) {
        this.scheduleRepository = scheduleRepository;
        this.shiftRepository = shiftRepository;
        this.userRepository = userRepository;
        this.referenceDataCacheService = referenceDataCacheService;
        this.registrationWindowPolicy = registrationWindowPolicy;
    }

    @Transactional(readOnly = true)
    public List<ShiftResponse> shifts() {
        return referenceDataCacheService.shiftDefinitions(() -> shiftRepository
                .findActiveShiftTimeValues().stream().map(ShiftResponse::new).toList());
    }

    @Transactional(readOnly = true)
    public ScheduleResponse get(CurrentUser actor, Long requestedUserId, LocalDate weekStart) {
        validateMonday(weekStart);
        UserAccount user = resolveUserForRead(actor, requestedUserId, weekStart);
        return scheduleRepository.findByUserIdAndWeekStart(user.getId(), weekStart)
                .map(ScheduleResponse::new)
                .orElseGet(() -> new ScheduleResponse(user.getId(), user.getTeam() == null ? null : user.getTeam().getId(), weekStart));
    }

    public ScheduleRegistrationWindowResponse registrationWindow(LocalDate weekStart) {
        return weekStart == null ? registrationWindowPolicy.current() : registrationWindowPolicy.forWeek(weekStart);
    }

    public List<ScheduleResponse> managementSchedules(CurrentUser actor, LocalDate weekStart) {
        if (!actor.getRole().hasDepartmentAccess()) throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        validateMonday(weekStart);
        return scheduleRepository.findByTeamIsNullAndWeekStart(weekStart).stream()
                .map(ScheduleResponse::new).toList();
    }

    @Transactional
    public ScheduleResponse replace(CurrentUser actor, LocalDate weekStart, ScheduleSubmitRequest request) {
        return replaceInternal(actor, weekStart, request, null);
    }

    @Transactional
    public ScheduleResponse replaceMine(CurrentUser actor, LocalDate weekStart, ScheduleSubmitRequest request) {
        return replaceInternal(actor, weekStart, request, actor.getUserId());
    }

    @Transactional
    public ScheduleMergeOutcome addMine(CurrentUser actor, LocalDate weekStart, List<ScheduleAddEntryRequest> requestedEntries) {
        if (actor == null || (actor.getRole() != UserRole.USER && actor.getRole() != UserRole.LEADER
                && actor.getRole() != UserRole.ADMIN)
                ) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        validateMonday(weekStart);
        registrationWindowPolicy.requireOpen(weekStart);
        long maxEntries = shiftRepository.countByActiveTrue() * 7;
        if (requestedEntries == null || requestedEntries.isEmpty() || requestedEntries.size() > maxEntries) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }

        UserAccount user = userRepository.findByIdForScheduleUpdate(actor.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        if ((user.getTeam() == null && user.getRole() != UserRole.ADMIN)
                || user.getRole() != actor.getRole() || user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }

        Map<String, ScheduleEntry> uniqueEntries = new LinkedHashMap<>();
        for (ScheduleAddEntryRequest requestedEntry : requestedEntries) {
            if (requestedEntry == null || requestedEntry.getWorkDate() == null
                    || requestedEntry.getShiftCode() == null || requestedEntry.getShiftCode().isBlank()) {
                throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
            }
            validateWorkDate(weekStart, requestedEntry.getWorkDate());
            String shiftCode = requestedEntry.getShiftCode().trim().toUpperCase(Locale.ROOT);
            ShiftDefinition shift = shiftRepository.findByCodeIgnoreCaseAndActiveTrue(shiftCode)
                    .orElseThrow(() -> new BusinessException(ErrorCode.REQUEST_BAD_FORMAT));
            String key = requestedEntry.getWorkDate() + ":" + shift.getId();
            uniqueEntries.putIfAbsent(key,
                    new ScheduleEntry(shift, requestedEntry.getWorkDate(), null));
        }

        ScheduleWeek scheduleWeek = scheduleRepository
                .findByUserIdAndWeekStartForUpdate(user.getId(), weekStart)
                .orElseGet(() -> new ScheduleWeek(user, user.getTeam(), weekStart));
        List<ScheduleEntry> additions = List.copyOf(uniqueEntries.values());
        int addedCount = scheduleWeek.addEntries(additions);
        if (addedCount > 0) {
            scheduleRepository.saveAndFlush(scheduleWeek);
        }
        return new ScheduleMergeOutcome(weekStart, additions.size(), addedCount);
    }

    @Transactional
    public ScheduleResponse markEntryOff(CurrentUser actor, Long entryId, ScheduleEntryOffRequest request) {
        if (actor == null || actor.getRole() != UserRole.ADMIN && actor.getRole() != UserRole.SYSTEM_ADMIN) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (entryId == null || request == null || request.getOff() == null || request.getExpectedVersion() == null) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        ScheduleWeek scheduleWeek = scheduleRepository.findByIdForOffUpdate(entryId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SCHEDULE_ENTRY_NOT_FOUND));
        if (!request.getExpectedVersion().equals(scheduleWeek.getVersion())) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
        if (!scheduleWeek.markEntryOff(entryId, request.getOff(), actor.getUserId())) {
            boolean entryExists = scheduleWeek.getEntries().stream()
                    .anyMatch(entry -> entryId.equals(entry.getId()));
            if (!entryExists) throw new BusinessException(ErrorCode.SCHEDULE_ENTRY_NOT_FOUND);
        }
        return new ScheduleResponse(scheduleRepository.saveAndFlush(scheduleWeek));
    }

    private ScheduleResponse replaceInternal(CurrentUser actor, LocalDate weekStart,
                                             ScheduleSubmitRequest request, Long forcedUserId) {
        validateMonday(weekStart);
        registrationWindowPolicy.requireOpen(weekStart);
        UserAccount user = resolveUser(actor, forcedUserId == null ? request.getUserId() : forcedUserId);
        ScheduleWeek scheduleWeek = scheduleRepository.findByUserIdAndWeekStart(user.getId(), weekStart)
                .orElseGet(() -> new ScheduleWeek(user, user.getTeam(), weekStart));
        if ((scheduleWeek.getId() != null && request.getExpectedVersion() == null)
                || (request.getExpectedVersion() != null && !request.getExpectedVersion().equals(scheduleWeek.getVersion()))) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }

        Set<String> uniqueEntries = new HashSet<>();
        if (request.getEntries().size() > shiftRepository.countByActiveTrue() * 7) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        List<ScheduleEntry> entries = request.getEntries().stream().map(entryRequest -> {
            validateWorkDate(weekStart, entryRequest.getWorkDate());
            String key = entryRequest.getWorkDate() + ":" + entryRequest.getShiftDefinitionId();
            if (!uniqueEntries.add(key)) {
                throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
            }
            ShiftDefinition shift = shiftRepository.findById(entryRequest.getShiftDefinitionId())
                    .filter(ShiftDefinition::isActive)
                    .orElseThrow(() -> new BusinessException(ErrorCode.REQUEST_BAD_FORMAT));
            return new ScheduleEntry(shift, entryRequest.getWorkDate(), entryRequest.getNote());
        }).toList();
        scheduleWeek.synchronizeEntries(entries);
        return new ScheduleResponse(scheduleRepository.saveAndFlush(scheduleWeek));
    }

    @Transactional(readOnly = true)
    public ScheduleSummaryResponse summary(CurrentUser actor, Long requestedTeamId, LocalDate weekStart) {
        validateMonday(weekStart);
        Long teamId = requestedTeamId;
        if (actor.getRole() == UserRole.LEADER || actor.getRole() == UserRole.USER) {
            if (actor.getTeamId() == null) {
                throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
            }
            if (teamId != null && !teamId.equals(actor.getTeamId())) {
                throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
            }
            teamId = actor.getTeamId();
        }
        List<ScheduleWeek> schedules = teamId == null
                ? scheduleRepository.findByWeekStart(weekStart)
                : scheduleRepository.findByTeamIdAndWeekStart(teamId, weekStart);
        schedules = schedules.stream()
                .sorted(Comparator.comparing(item -> item.getUser().getFullName()))
                .toList();
        return new ScheduleSummaryResponse(weekStart, teamId,
                schedules.stream().map(ScheduleResponse::new).toList());
    }

    private UserAccount resolveUser(CurrentUser actor, Long requestedUserId) {
        Long userId = requestedUserId == null ? actor.getUserId() : requestedUserId;
        if (actor.getRole() == UserRole.USER && !actor.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.LEADER && actor.getTeamId() == null) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        if (actor.getRole() == UserRole.LEADER
                && (user.getTeam() == null || !actor.getTeamId().equals(user.getTeam().getId()))) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (user.getTeam() == null && !(actor.getRole() == UserRole.ADMIN
                && actor.getUserId().equals(user.getId()))) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        return user;
    }

    private UserAccount resolveUserForRead(CurrentUser actor, Long requestedUserId, LocalDate weekStart) {
        Long userId = requestedUserId == null ? actor.getUserId() : requestedUserId;
        if (actor.getRole() == UserRole.USER && !actor.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.LEADER && actor.getTeamId() == null) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        if (user.getTeam() == null && !actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        if (actor.getRole() == UserRole.LEADER) {
            ScheduleWeek schedule = scheduleRepository.findByUserIdAndWeekStart(userId, weekStart).orElse(null);
            if (schedule == null && !actor.getTeamId().equals(user.getTeam().getId())) {
                throw new BusinessException(ErrorCode.USER_NOT_FOUND);
            }
            if (schedule != null && !actor.getTeamId().equals(schedule.getTeam().getId())) {
                throw new BusinessException(ErrorCode.USER_NOT_FOUND);
            }
        }
        return user;
    }

    private void validateMonday(LocalDate weekStart) {
        if (weekStart == null || weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new BusinessException(ErrorCode.SCHEDULE_INVALID_WEEK);
        }
    }

    private void validateWorkDate(LocalDate weekStart, LocalDate workDate) {
        if (workDate.isBefore(weekStart) || workDate.isAfter(weekStart.plusDays(6))) {
            throw new BusinessException(ErrorCode.SCHEDULE_DATE_OUT_OF_WEEK);
        }
    }
}
