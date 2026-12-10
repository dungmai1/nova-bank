package com.novabank.identity.service;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.identity.repository.AuthSessionRepository;

/**
 * Keeps auth_sessions from growing forever. Only rows past their expiry are deleted: a session that
 * was revoked but is still within its lifetime is the evidence that reuse detection reads, so it
 * must survive until it expires on its own.
 */
@Component
public class SessionPurge {

    private static final Logger log = LoggerFactory.getLogger(SessionPurge.class);

    private final AuthSessionRepository sessions;

    public SessionPurge(AuthSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Scheduled(fixedDelayString = "${nova.identity.session-purge-interval-ms:3600000}")
    @Transactional
    public void purge() {
        try {
            int deleted = sessions.deleteExpired(Instant.now());
            if (deleted > 0) {
                log.info("Purged {} expired auth sessions", deleted);
            }
        } catch (Exception e) {
            log.warn("Session purge failed: {}", e.getMessage());
        }
    }
}
