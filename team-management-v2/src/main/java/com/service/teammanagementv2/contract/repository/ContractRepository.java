package com.service.teammanagementv2.contract.repository;

import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.domain.ContractStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.List;

public interface ContractRepository extends JpaRepository<Contract, Long>, JpaSpecificationExecutor<Contract> {

    @Override
    @EntityGraph(attributePaths = {"owner", "team"})
    Page<Contract> findAll(org.springframework.data.jpa.domain.Specification<Contract> specification,
                           Pageable pageable);

    Page<Contract> findByStatus(ContractStatus status, Pageable pageable);

    Page<Contract> findByTeamIdAndStatus(Long teamId, ContractStatus status, Pageable pageable);

    Page<Contract> findByOwnerIdAndStatus(Long ownerId, ContractStatus status, Pageable pageable);

    Page<Contract> findByTeamIdAndOwnerIdAndStatus(Long teamId, Long ownerId, ContractStatus status, Pageable pageable);

    Page<Contract> findByStatusAndClosedDateBetween(ContractStatus status, LocalDate from, LocalDate to, Pageable pageable);

    Page<Contract> findByTeamIdAndStatusAndClosedDateBetween(Long teamId, ContractStatus status, LocalDate from, LocalDate to, Pageable pageable);

    Page<Contract> findByOwnerIdAndStatusAndClosedDateBetween(Long ownerId, ContractStatus status, LocalDate from, LocalDate to, Pageable pageable);

    Page<Contract> findByTeamIdAndOwnerIdAndStatusAndClosedDateBetween(Long teamId, Long ownerId, ContractStatus status, LocalDate from, LocalDate to, Pageable pageable);

    long countByStatus(ContractStatus status);

    long countByTeamIdAndStatus(Long teamId, ContractStatus status);

    long countByOwnerIdAndStatus(Long ownerId, ContractStatus status);

    @EntityGraph(attributePaths = {"owner", "team"})
    List<Contract> findAllByStatusAndClosedDateBetween(ContractStatus status, LocalDate from, LocalDate to);

    @EntityGraph(attributePaths = {"owner", "team"})
    List<Contract> findAllByTeamIdAndStatusAndClosedDateBetween(
            Long teamId, ContractStatus status, LocalDate from, LocalDate to
    );

    @EntityGraph(attributePaths = {"owner", "team"})
    List<Contract> findAllByOwnerIdAndStatusAndClosedDateBetween(
            Long ownerId, ContractStatus status, LocalDate from, LocalDate to
    );

    @EntityGraph(attributePaths = {"owner", "team"})
    List<Contract> findAllByStatus(ContractStatus status);

    @EntityGraph(attributePaths = {"owner", "team"})
    List<Contract> findAllByTeamIdAndStatus(Long teamId, ContractStatus status);

    @EntityGraph(attributePaths = {"owner", "team"})
    List<Contract> findAllByOwnerIdAndStatus(Long ownerId, ContractStatus status);
}
