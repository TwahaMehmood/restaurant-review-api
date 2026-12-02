package com.toptal.restaurants.service;

import com.toptal.restaurants.domain.AuditAction;
import com.toptal.restaurants.domain.AuditEvent;
import com.toptal.restaurants.logging.CorrelationIdFilter;
import com.toptal.restaurants.repository.AuditEventRepository;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditEventRepository auditEventRepository;

    public AuditService(AuditEventRepository auditEventRepository) {
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID actorUserId, AuditAction action, String targetType, UUID targetId) {
        auditEventRepository.save(new AuditEvent(
                actorUserId,
                action,
                targetType,
                targetId,
                MDC.get(CorrelationIdFilter.MDC_KEY)));
    }
}
