package com.service.teammanagementv2.dailyreport.repository;

import com.service.teammanagementv2.dailyreport.domain.DailyReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DailyReportRepository extends JpaRepository<DailyReport, Long>, JpaSpecificationExecutor<DailyReport> {

    @EntityGraph(attributePaths = {"user", "team"})
    Optional<DailyReport> findByUserIdAndReportDate(Long userId, LocalDate reportDate);

    boolean existsByUserIdAndReportDate(Long userId, LocalDate reportDate);

    @EntityGraph(attributePaths = {"user", "team"})
    List<DailyReport> findByUserIdInAndReportDate(Collection<Long> userIds, LocalDate reportDate);

    @Override
    @EntityGraph(attributePaths = {"user", "team"})
    Page<DailyReport> findAll(Specification<DailyReport> specification, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"user", "team"})
    Optional<DailyReport> findById(Long id);
}
