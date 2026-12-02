package com.toptal.restaurants.repository;

import com.toptal.restaurants.domain.AuditEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {

    List<AuditEvent> findByCorrelationIdOrderByOccurredAtAsc(String correlationId);
}
