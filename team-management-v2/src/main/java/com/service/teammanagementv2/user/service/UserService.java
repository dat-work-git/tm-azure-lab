package com.service.teammanagementv2.user.service;

import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.common.security.SessionRevocationService;
import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.user.dto.UserCreateRequest;
import com.service.teammanagementv2.user.dto.UserResponse;
import com.service.teammanagementv2.user.dto.UserUpdateRequest;
import com.service.teammanagementv2.user.dto.UserAssignmentRequest;
import com.service.teammanagementv2.user.dto.UserManagementUpdateRequest;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserAccountRepository userRepository;
    private final TeamRepository teamRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionRevocationService sessionRevocationService;
    private final AuditService auditService;

    public UserService(
            UserAccountRepository userRepository,
            TeamRepository teamRepository,
            PasswordEncoder passwordEncoder,
            SessionRevocationService sessionRevocationService,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.teamRepository = teamRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionRevocationService = sessionRevocationService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list(CurrentUser actor) {
        return list(actor, null, null, null, null);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list(CurrentUser actor, Long requestedTeamId, UserRole requestedRole,
                                   UserStatus requestedStatus, String keyword) {
        List<UserAccount> users;
        if (actor.getRole().hasDepartmentAccess()) {
            users = userRepository.findAll(Sort.by(Sort.Direction.ASC, "fullName"));
        } else if (actor.getRole() == UserRole.LEADER) {
            if (actor.getTeamId() == null) {
                throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
            }
            users = userRepository.findByTeamIdOrderByFullNameAsc(actor.getTeamId());
        } else {
            if (actor.getTeamId() == null) {
                throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
            }
            users = userRepository.findById(actor.getUserId()).stream().toList();
        }
        Long teamId = actor.getRole() == UserRole.LEADER || actor.getRole() == UserRole.USER
                ? actor.getTeamId() : requestedTeamId;
        String normalizedKeyword = keyword == null ? null : keyword.trim().toLowerCase();
        return users.stream()
                .filter(user -> teamId == null || user.getTeam() != null && teamId.equals(user.getTeam().getId()))
                .filter(user -> requestedRole == null || requestedRole == user.getRole())
                .filter(user -> requestedStatus == null || requestedStatus == user.getStatus())
                .filter(user -> normalizedKeyword == null || normalizedKeyword.isBlank()
                        || user.getUsername().toLowerCase().contains(normalizedKeyword)
                        || user.getFullName().toLowerCase().contains(normalizedKeyword))
                .map(UserResponse::new).toList();
    }

    @Transactional
    public UserResponse create(CurrentUser actor, UserCreateRequest request) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.ADMIN
                && request.getRole() != UserRole.USER && request.getRole() != UserRole.LEADER) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.DIRECTOR
                && (request.getRole() == UserRole.DIRECTOR || request.getRole() == UserRole.SYSTEM_ADMIN)) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        String username = request.getUsername().trim();
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new BusinessException(ErrorCode.USER_USERNAME_EXISTS);
        }
        if (request.getEmail() != null && !request.getEmail().isBlank()
                && userRepository.existsByEmailIgnoreCase(request.getEmail().trim())) {
            throw new BusinessException(ErrorCode.USER_EMAIL_EXISTS);
        }
        Team team = request.getTeamId() == null ? null : teamRepository.findById(request.getTeamId())
                .orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_FOUND));
        if (team != null && !"ACTIVE".equals(team.getStatus())) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        validateScope(actor, request.getRole(), team);
        if (request.getRole() == UserRole.LEADER && userRepository.existsByTeamIdAndRoleAndStatus(
                team.getId(), UserRole.LEADER, UserStatus.ACTIVE)) {
            throw new BusinessException(ErrorCode.TEAM_LEADER_ALREADY_ASSIGNED);
        }

        UserAccount user = new UserAccount(
                team,
                username,
                passwordEncoder.encode(request.getPassword()),
                request.getFullName().trim(),
                request.getEmail(),
                request.getPhone(),
                request.getRole()
        );
        UserAccount saved = userRepository.save(user);
        if (request.getRole() == UserRole.LEADER) {
            team.assignLeader(saved);
        }
        auditService.record(actor.getUserId(), "CREATE", "USER", saved.getId(), null, null, null, null, null);
        return new UserResponse(saved);
    }

    @Transactional(readOnly = true)
    public UserResponse get(CurrentUser actor, Long userId) {
        UserAccount user = findUser(userId);
        assertCanRead(actor, user);
        return new UserResponse(user);
    }

    @Transactional
    public UserResponse update(CurrentUser actor, Long userId, UserUpdateRequest request) {
        UserAccount user = findUser(userId);
        assertCanManageTarget(actor, user, actor.getUserId().equals(userId));
        assertExpectedVersion(request.getExpectedVersion(), user.getVersion());
        if (!actor.getUserId().equals(userId)
                && !actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            userRepository.findByEmailIgnoreCase(request.getEmail().trim()).ifPresent(existing -> {
                if (!existing.getId().equals(userId)) {
                    throw new BusinessException(ErrorCode.USER_EMAIL_EXISTS);
                }
            });
        }
        String email = normalize(request.getEmail());
        boolean emailChanged = !Objects.equals(user.getEmail(), email);
        user.updateProfile(request.getFullName().trim(), email, normalize(request.getPhone()));
        if (emailChanged) {
            user.revokeSessions();
            sessionRevocationService.revokeAll(user.getUsername());
        }
        auditService.record(actor.getUserId(), "UPDATE", "USER", userId, null, null, null, null, null);
        userRepository.flush();
        return new UserResponse(user);
    }

    @Transactional
    public UserResponse manage(CurrentUser actor, Long userId, UserManagementUpdateRequest request) {
        if (actor.getRole() != UserRole.SYSTEM_ADMIN) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }

        UserAccount user = findUser(userId);
        assertExpectedVersion(request.getExpectedVersion(), user.getVersion());
        assertSystemAdminCanChange(actor, user, request.getRole(), user.getStatus());

        String email = normalize(request.getEmail());
        if (email != null) {
            userRepository.findByEmailIgnoreCase(email).ifPresent(existing -> {
                if (!existing.getId().equals(userId)) {
                    throw new BusinessException(ErrorCode.USER_EMAIL_EXISTS);
                }
            });
        }

        Team nextTeam = request.getTeamId() == null ? null : findTeam(request.getTeamId());
        validateScope(actor, request.getRole(), nextTeam);
        Long currentTeamId = user.getTeam() == null ? null : user.getTeam().getId();
        boolean assignmentChanged = user.getRole() != request.getRole()
                || !Objects.equals(currentTeamId, request.getTeamId());
        if (assignmentChanged && nextTeam != null && !"ACTIVE".equals(nextTeam.getStatus())) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        if (request.getRole() == UserRole.LEADER
                && userRepository.findByTeamIdAndRoleAndStatus(request.getTeamId(), UserRole.LEADER, UserStatus.ACTIVE)
                .filter(existing -> !existing.getId().equals(userId)).isPresent()) {
            throw new BusinessException(ErrorCode.TEAM_LEADER_ALREADY_ASSIGNED);
        }
        if (request.getRole() == UserRole.LEADER && nextTeam != null && nextTeam.getLeader() != null
                && !nextTeam.getLeader().getId().equals(userId)) {
            throw new BusinessException(ErrorCode.TEAM_LEADER_ALREADY_ASSIGNED);
        }

        String previousEmail = user.getEmail();
        boolean emailChanged = !Objects.equals(previousEmail, email);
        user.updateProfile(request.getFullName().trim(), email, normalize(request.getPhone()));
        if (assignmentChanged) {
            applyAssignment(user, nextTeam, request.getRole());
        }
        if (emailChanged && !assignmentChanged) {
            user.revokeSessions();
        }
        if (emailChanged || assignmentChanged) {
            sessionRevocationService.revokeAll(user.getUsername());
        }
        auditService.record(actor.getUserId(), "MANAGEMENT_UPDATE", "USER", userId,
                null, null, null, null, null);
        userRepository.flush();
        return new UserResponse(user);
    }

    @Transactional
    public UserResponse assign(CurrentUser actor, Long userId, UserAssignmentRequest request) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        UserAccount user = findUser(userId);
        assertCanManageTarget(actor, user, false);
        assertExpectedVersion(request.getExpectedVersion(), user.getVersion());
        validateScope(actor, request.getRole(), request.getTeamId() == null ? null : findTeam(request.getTeamId()));
        Team team = request.getTeamId() == null ? null : findTeam(request.getTeamId());
        if (team != null && !"ACTIVE".equals(team.getStatus())) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        if (request.getRole() == UserRole.LEADER
                && userRepository.findByTeamIdAndRoleAndStatus(request.getTeamId(), UserRole.LEADER, UserStatus.ACTIVE)
                .filter(existing -> !existing.getId().equals(userId)).isPresent()) {
            throw new BusinessException(ErrorCode.TEAM_LEADER_ALREADY_ASSIGNED);
        }
        if (request.getRole() == UserRole.LEADER && team != null && team.getLeader() != null
                && !team.getLeader().getId().equals(userId)) {
            throw new BusinessException(ErrorCode.TEAM_LEADER_ALREADY_ASSIGNED);
        }
        assertSystemAdminCanChange(actor, user, request.getRole(), user.getStatus());
        applyAssignment(user, team, request.getRole());
        sessionRevocationService.revokeAll(user.getUsername());
        auditService.record(actor.getUserId(), "ASSIGNMENT_CHANGE", "USER", userId, null, null, null, null, null);
        userRepository.flush();
        return new UserResponse(user);
    }

    private void applyAssignment(UserAccount user, Team team, UserRole role) {
        Long userId = user.getId();
        Team previousTeam = user.getTeam();
        Team previousLeaderTeam = previousTeam != null && previousTeam.getLeader() != null
                && previousTeam.getLeader().getId().equals(userId) ? previousTeam : null;
        if (previousLeaderTeam != null && (team == null || !team.getId().equals(previousTeam.getId())
                || role == UserRole.USER)) {
            previousLeaderTeam.assignLeader(null);
        }
        user.changeAssignment(team, role);
        if (role == UserRole.LEADER && team != null) {
            team.assignLeader(user);
        }
    }

    @Transactional
    public UserResponse changeStatus(CurrentUser actor, Long userId, UserStatus status, Long expectedVersion) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        UserAccount user = findUser(userId);
        assertCanManageTarget(actor, user, false);
        assertExpectedVersion(expectedVersion, user.getVersion());
        assertSystemAdminCanChange(actor, user, user.getRole(), status);
        if (status == UserStatus.ACTIVE && user.getRole() == UserRole.LEADER
                && user.getTeam() != null
                && userRepository.findByTeamIdAndRoleAndStatus(user.getTeam().getId(), UserRole.LEADER, UserStatus.ACTIVE)
                .filter(existing -> !existing.getId().equals(userId)).isPresent()) {
            throw new BusinessException(ErrorCode.TEAM_LEADER_ALREADY_ASSIGNED);
        }
        if (status != UserStatus.ACTIVE && user.getTeam() != null && user.getTeam().getLeader() != null
                && user.getTeam().getLeader().getId().equals(userId)) {
            user.getTeam().assignLeader(null);
        }
        user.changeStatus(status);
        sessionRevocationService.revokeAll(user.getUsername());
        auditService.record(actor.getUserId(), "STATUS_CHANGE", "USER", userId, null, null, null, null, null);
        userRepository.flush();
        return new UserResponse(user);
    }

    @Transactional
    public void resetPassword(CurrentUser actor, Long userId, String password, Long expectedVersion) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        UserAccount user = findUser(userId);
        assertCanManageTarget(actor, user, false);
        assertExpectedVersion(expectedVersion, user.getVersion());
        user.changePassword(passwordEncoder.encode(password));
        sessionRevocationService.revokeAll(user.getUsername());
        auditService.record(actor.getUserId(), "RESET_PASSWORD", "USER", userId, null, null, null, null, null);
    }

    @Transactional
    public void forceLogout(CurrentUser actor, Long userId, Long expectedVersion) {
        if (!actor.getRole().hasDepartmentAccess()) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        UserAccount user = findUser(userId);
        assertCanManageTarget(actor, user, false);
        assertExpectedVersion(expectedVersion, user.getVersion());
        user.revokeSessions();
        sessionRevocationService.revokeAll(user.getUsername());
        auditService.record(actor.getUserId(), "REVOKE_SESSIONS", "USER", userId, null, null, null, null, null);
    }

    private UserAccount findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
    }

    private Team findTeam(Long teamId) {
        return teamRepository.findById(teamId)
                .orElseThrow(() -> new BusinessException(ErrorCode.TEAM_NOT_FOUND));
    }

    private void assertCanRead(CurrentUser actor, UserAccount user) {
        if (actor.getRole().hasDepartmentAccess()
                || actor.getUserId().equals(user.getId())) {
            return;
        }
        if (actor.getRole() == UserRole.LEADER && actor.getTeamId() != null && user.getTeam() != null
                && actor.getTeamId().equals(user.getTeam().getId())) {
            return;
        }
        throw new BusinessException(ErrorCode.USER_NOT_FOUND);
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void validateScope(CurrentUser actor, UserRole role, Team team) {
        boolean teamRequired = role == UserRole.LEADER || role == UserRole.USER;
        if (teamRequired && team == null) {
            throw new BusinessException(ErrorCode.TEAM_NOT_FOUND);
        }
        if (!teamRequired && role != UserRole.ADMIN && team != null) {
            throw new BusinessException(ErrorCode.REQUEST_BAD_FORMAT);
        }
        if (actor.getRole() == UserRole.LEADER
                && (role != UserRole.USER || team == null || !actor.getTeamId().equals(team.getId()))) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.ADMIN
                && role != UserRole.LEADER
                && role != UserRole.USER) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.DIRECTOR
                && (role == UserRole.DIRECTOR || role == UserRole.SYSTEM_ADMIN)) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
    }

    private void assertCanManageTarget(CurrentUser actor, UserAccount target, boolean selfUpdate) {
        if (target.getRole() == UserRole.SYSTEM_ADMIN && actor.getRole() != UserRole.SYSTEM_ADMIN) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (target.getRole() == UserRole.DIRECTOR && actor.getRole() != UserRole.SYSTEM_ADMIN) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
        if (actor.getRole() == UserRole.ADMIN && target.getRole() == UserRole.ADMIN && !selfUpdate) {
            throw new BusinessException(ErrorCode.AUTH_FORBIDDEN);
        }
    }

    private void assertSystemAdminCanChange(CurrentUser actor, UserAccount target, UserRole nextRole, UserStatus nextStatus) {
        if (target.getRole() == UserRole.SYSTEM_ADMIN
                && actor.getRole() == UserRole.SYSTEM_ADMIN
                && (nextRole != UserRole.SYSTEM_ADMIN || nextStatus != UserStatus.ACTIVE)
                && userRepository.findByRoleAndStatusForUpdate(UserRole.SYSTEM_ADMIN, UserStatus.ACTIVE).size() <= 1) {
            throw new BusinessException(ErrorCode.USER_LAST_SYSTEM_ADMIN);
        }
    }

    private void assertExpectedVersion(Long expectedVersion, Long actualVersion) {
        if (expectedVersion == null || !expectedVersion.equals(actualVersion)) {
            throw new BusinessException(ErrorCode.DATA_STALE_VERSION);
        }
    }
}
