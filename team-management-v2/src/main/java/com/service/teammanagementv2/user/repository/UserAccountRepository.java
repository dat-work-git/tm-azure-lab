package com.service.teammanagementv2.user.repository;

import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.user.domain.UserStatus;
import com.service.teammanagementv2.common.security.UserRole;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.List;
import java.util.Collection;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    @EntityGraph(attributePaths = "team")
    Optional<UserAccount> findByUsernameIgnoreCase(String username);

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    Optional<UserAccount> findByIdAndStatus(Long id, UserStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserAccount user where user.id = :id")
    Optional<UserAccount> findByIdForScheduleUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = "team")
    @Query("select account from UserAccount account where account.id = :id")
    Optional<UserAccount> findByIdWithTeam(@Param("id") Long id);

    @EntityGraph(attributePaths = "team")
    List<UserAccount> findByTeamIdOrderByFullNameAsc(Long teamId);

    @EntityGraph(attributePaths = "team")
    List<UserAccount> findByTeamIdAndStatusOrderByFullNameAsc(Long teamId, UserStatus status);

    @EntityGraph(attributePaths = "team")
    List<UserAccount> findByTeamIdAndStatusAndRoleInOrderByFullNameAsc(
            Long teamId, UserStatus status, Collection<UserRole> roles);

    @EntityGraph(attributePaths = "team")
    List<UserAccount> findByStatusAndRoleInOrderByFullNameAsc(UserStatus status, Collection<UserRole> roles);

    @Query(value = "select user from UserAccount user join fetch user.team team left join fetch team.leader teamLeader " +
            "where user.status = :status and team.status = 'ACTIVE' " +
            "and (user.role in :eligibleRoles or (user.role = :adminRole and teamLeader.id = user.id)) " +
            "and (:teamId is null or team.id = :teamId) " +
            "and (:ownerUserId is null or user.id = :ownerUserId) " +
             "and (lower(user.fullName) like concat('%', :keyword, '%') " +
            "or lower(user.username) like concat('%', :keyword, '%') " +
            "or lower(user.email) like concat('%', :keyword, '%')) " +
            "order by user.fullName asc, user.id asc",
            countQuery = "select count(user) from UserAccount user join user.team team left join team.leader teamLeader " +
                    "where user.status = :status and team.status = 'ACTIVE' " +
                    "and (user.role in :eligibleRoles or (user.role = :adminRole and teamLeader.id = user.id)) " +
                    "and (:teamId is null or team.id = :teamId) " +
                    "and (:ownerUserId is null or user.id = :ownerUserId) " +
                     "and (lower(user.fullName) like concat('%', :keyword, '%') " +
                    "or lower(user.username) like concat('%', :keyword, '%') " +
                    "or lower(user.email) like concat('%', :keyword, '%'))")
    Page<UserAccount> findContractOwnerOptions(@Param("status") UserStatus status,
                                                @Param("eligibleRoles") Collection<UserRole> eligibleRoles,
                                                @Param("adminRole") UserRole adminRole,
                                                @Param("teamId") Long teamId,
                                                @Param("ownerUserId") Long ownerUserId,
                                                @Param("keyword") String keyword,
                                                Pageable pageable);

    @EntityGraph(attributePaths = "team")
    @Query("select user from UserAccount user where user.status = :status and user.role in :roles " +
            "and user.team.status = 'ACTIVE' and (:teamId is null or user.team.id = :teamId) " +
            "order by user.fullName asc")
    Page<UserAccount> findEligibleReportUsers(@Param("status") UserStatus status,
                                              @Param("roles") Collection<UserRole> roles,
                                              @Param("teamId") Long teamId,
                                              Pageable pageable);

    @EntityGraph(attributePaths = "team")
    @Query("select user from UserAccount user where user.status = :status and user.role in :roles " +
            "and user.team.status = 'ACTIVE' and (:teamId is null or user.team.id = :teamId) " +
            "order by user.fullName asc")
    List<UserAccount> findEligibleReportUsers(@Param("status") UserStatus status,
                                               @Param("roles") Collection<UserRole> roles,
                                               @Param("teamId") Long teamId);

    @EntityGraph(attributePaths = "team")
    Optional<UserAccount> findByTeamIdAndRoleAndStatus(Long teamId, UserRole role, UserStatus status);

    @Override
    @EntityGraph(attributePaths = "team")
    List<UserAccount> findAll(Sort sort);

    long countByTeamIdAndStatus(Long teamId, UserStatus status);

    boolean existsByTeamIdAndRoleAndStatus(Long teamId, UserRole role, UserStatus status);

    boolean existsByRole(UserRole role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserAccount user where user.role = :role and user.status = :status")
    List<UserAccount> findByRoleAndStatusForUpdate(@Param("role") UserRole role, @Param("status") UserStatus status);
}
