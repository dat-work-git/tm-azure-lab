package com.service.teammanagementv2.user.repository;

import com.service.teammanagementv2.user.domain.Team;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findByCodeIgnoreCase(String code);

    List<Team> findByStatusOrderByNameAsc(String status);
}
