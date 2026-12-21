package com.service.teammanagementv2.team.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.common.security.SessionRevocationService;
import com.service.teammanagementv2.referencecache.ReferenceDataCacheService;
import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.team.dto.TeamRequest;
import com.service.teammanagementv2.team.dto.TeamResponse;
import com.service.teammanagementv2.team.dto.TeamDetailResponse;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import com.service.teammanagementv2.user.dto.UserSummaryResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class TeamService {

    private final TeamRepository teamRepository;
    private final UserAccountRepository userRepository;
    private final AuditService auditService;
    private final SessionRevocationService sessionRevocationService;
    private final ReferenceDataCacheService referenceDataCacheService;

    public TeamService(TeamRepository teamRepository, UserAccountRepository userRepository, AuditService auditService,
                       SessionRevocationService sessionRevocationService,
                       ReferenceDataCacheService referenceDataCacheService) {
        this.teamRepository = teamRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.sessionRevocationService = sessionRevocationService;
        this.referenceDataCacheService = referenceDataCacheService;
    }

    @Transactional(readOnly = true)
    public List<TeamResponse> list() {
        return allCachedTeams().stream().filter(team -> "ACTIVE".equals(team.getStatus())).toList();
    }

    @Transactional(readOnly = true)
    public List<TeamResponse> list(CurrentUser actor) {
        if (!actor.getRole().hasDepartmentAccess() && actor.getTeamId() == null) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        List<TeamResponse> teams = allCachedTeams();
        if (actor.getRole().hasDepartmentAccess()) return teams;
        return teams.stream().filter(team -> actor.getTeamId().equals(team.getId())).toList();
    }

    private List<TeamResponse> allCachedTeams() {
        return referenceDataCacheService.teamOptions(() -> teamRepository
                .findAll(org.springframework.data.domain.Sort.by("name"))
                .stream().map(TeamResponse::new).toList());
    }

    @Transactional
    public TeamResponse create(CurrentUser actor, TeamRequest request) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (teamRepository.findByCodeIgnoreCase(request.getCode().trim()).isPresent()) {
            throw new BusinessException(ErrorCode.TEAM_CODE_EXISTS);
        }
        Team team = new Team(request.getCode().trim(), request.getName().trim(), request.getDescription());
        Team saved = teamRepository.save(team);
        auditService.record(actor.getUserId(), "CREATE", "TEAM", saved.getId(), null, null, null, null, null);
        return new TeamResponse(saved);
    }

    @Transactional(readOnly = true)
    public TeamDetailResponse get(CurrentUser actor, Long teamId) {
        Team team = findTeam(teamId);
        if (actor.getRole() == UserRole.USER || actor.getRole() == UserRole.LEADER) {
            if (!teamId.equals(actor.getTeamId())) {
                throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
            }
        }
        List<UserAccount> members = actor.getRole() == UserRole.USER
                ? userRepository.findById(actor.getUserId()).stream().toList()
                : userRepository.findByTeamIdOrderByFullNameAsc(teamId);
        return new TeamDetailResponse(team,
                team.getLeader() == null ? null : new UserSummaryResponse(team.getLeader()),
                members.stream().map(UserSummaryResponse::new).toList());
    }

    @Transactional(readOnly = true)
    public List<UserSummaryResponse> members(CurrentUser actor, Long teamId) {
        if (actor.getRole() == UserRole.LEADER && !teamId.equals(actor.getTeamId())) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.USER) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        findTeam(teamId);
        return userRepository.findByTeamIdOrderByFullNameAsc(teamId).stream()
                .map(UserSummaryResponse::new).toList();
    }

    @Transactional
    public TeamResponse update(CurrentUser actor, Long teamId, TeamRequest request) {
        requireAdmin(actor);
        Team team = findTeam(teamId);
        assertExpectedVersion(request.getExpectedVersion(), team.getVersion());
        teamRepository.findByCodeIgnoreCase(request.getCode().trim()).ifPresent(existing -> {
            if (!existing.getId().equals(teamId)) {
                throw new BusinessException(ErrorCode.TEAM_CODE_EXISTS);
            }
        });
        team.updateDetails(request.getCode().trim(), request.getName().trim(), request.getDescription());
        auditService.record(actor.getUserId(), "UPDATE", "TEAM", teamId, null, null, null, null, null);
        teamRepository.flush();
        return new TeamResponse(team);
    }

    @Transactional
    public TeamResponse changeStatus(CurrentUser actor, Long teamId, String status, Long expectedVersion) {
        requireAdmin(actor);
        if (!"ACTIVE".equalsIgnoreCase(status) && !"INACTIVE".equalsIgnoreCase(status)) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        Team team = findTeam(teamId);
        assertExpectedVersion(expectedVersion, team.getVersion());
        team.changeStatus(status.toUpperCase());
        userRepository.findByTeamIdOrderByFullNameAsc(teamId).forEach(user -> {
            user.revokeSessions();
            sessionRevocationService.revokeAll(user.getUsername());
        });
        auditService.record(actor.getUserId(), "STATUS_CHANGE", "TEAM", teamId, null, null, null, null, null);
        teamRepository.flush();
        return new TeamResponse(team);
    }

    @Transactional
    public TeamDetailResponse assignLeader(CurrentUser actor, Long teamId, Long userId, Long expectedVersion) {
        requireAdmin(actor);
        Team team = findTeam(teamId);
        assertExpectedVersion(expectedVersion, team.getVersion());
        if (!"ACTIVE".equals(team.getStatus())) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        UserAccount target = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        if ((target.getTeam() == null && target.getRole() != UserRole.ADMIN)
                || (target.getTeam() != null && !teamId.equals(target.getTeam().getId()))
                || target.getStatus() != UserStatus.ACTIVE
                || !List.of(UserRole.USER, UserRole.LEADER, UserRole.ADMIN).contains(target.getRole())) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        if (target.getId().equals(team.getLeader() == null ? null : team.getLeader().getId())) {
            return get(actor, teamId);
        }
        UserAccount currentLeader = team.getLeader();
        if (currentLeader != null) {
            if (currentLeader.getRole() == UserRole.LEADER) {
                currentLeader.changeAssignment(team, UserRole.USER);
            }
            sessionRevocationService.revokeAll(currentLeader.getUsername());
        }
        userRepository.flush();
        if (target.getRole() != UserRole.ADMIN && target.getRole() != UserRole.LEADER) {
            target.changeAssignment(team, UserRole.LEADER);
            sessionRevocationService.revokeAll(target.getUsername());
        }
        if (target.getTeam() == null) {
            target.changeAssignment(team, UserRole.ADMIN);
            sessionRevocationService.revokeAll(target.getUsername());
        }
        team.assignLeader(target);
        auditService.record(actor.getUserId(), "ASSIGN_LEADER", "TEAM", teamId, null, null, null, null, null);
        teamRepository.flush();
        return get(actor, teamId);
    }

    private Team findTeam(Long teamId) {
        return teamRepository.findById(teamId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_FOUND));
    }

    private void requireAdmin(CurrentUser actor) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
    }

    private void assertExpectedVersion(Long expectedVersion, Long actualVersion) {
        if (expectedVersion == null || !expectedVersion.equals(actualVersion)) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
    }

}
