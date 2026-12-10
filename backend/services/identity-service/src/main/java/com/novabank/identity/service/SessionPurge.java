package com.novabank.identity.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.novabank.identity.repository.AuthSessionRepository;

/**
 * Keeps auth_sessions from growing forever. Only rows past their expiry are deleted: a session that
 * was revoked but is still within its lifetime is the evidence that reuse detection reads, so it
 * must survive until it expires on its own.
 *
 * <p>The purge runs in a transaction of its own so the catch wraps it: a failed delete rolls back
 * on its own and is logged, and a caller that asked for a purge keeps its own transaction intact.
 */
@Component
public class SessionPurge {

    private static final Logger log = LoggerFactory.getLogger(SessionPurge.class);

    private final AuthSessionRepository sessions;
    private final TransactionTemplate transactions;

    public SessionPurge(AuthSessionRepository sessions, PlatformTransactionManager transactionManager) {
        this.sessions = sessions;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Scheduled(fixedDelayString = "${nova.identity.session-purge-interval-ms:3600000}")
    public void purge() {
        try {
            Integer deleted = transactions.execute(status -> sessions.deleteExpired(Instant.now()));
            if (deleted != null && deleted > 0) {
                log.info("Purged {} expired auth sessions", deleted);
            }
        } catch (Exception e) {
            log.warn("Session purge failed: {}", e.getMessage());
        }
    }
}
