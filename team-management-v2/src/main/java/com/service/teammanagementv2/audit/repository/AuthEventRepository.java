package com.service.teammanagementv2.audit.repository;

import com.service.teammanagementv2.audit.domain.AuthEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthEventRepository extends JpaRepository<AuthEvent, Long> {
}
