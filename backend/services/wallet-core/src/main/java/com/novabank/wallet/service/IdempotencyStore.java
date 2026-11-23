package com.novabank.wallet.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotency reservation happens before any remote call, so a retry with the same key can
 * never move money twice. The row is completed atomically with the transfer in the executor
 * transaction; failures store a replayable problem response.
 */
@Repository
public class IdempotencyStore {

    private final JdbcTemplate jdbc;

    public IdempotencyStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Row(
            UUID userId,
            String key,
            String requestHash,
            String state,
            UUID transferId,
            Integer responseStatus,
            String failureCode,
            String failureDetail,
            boolean retryable,
            Instant updatedAt
    ) {
    }

    public record Reservation(boolean inserted, Row row) {
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Reservation reserve(UUID userId, String key, String requestHash) {
        int inserted = jdbc.update("""
                insert into idempotency_keys
                    (user_id, idem_key, request_hash, state, retryable, created_at, updated_at)
                values (?, ?, ?, 'RESERVED', false, now(), now())
                on conflict (user_id, idem_key) do nothing
                """, userId, key, requestHash);
        Row row = find(userId, key)
                .orElseThrow(() -> new IllegalStateException("Idempotency reservation disappeared"));
        return new Reservation(inserted == 1, row);
    }

    public Optional<Row> find(UUID userId, String key) {
        List<Row> rows = jdbc.query("""
                select user_id, idem_key, request_hash, state, transfer_id, response_status,
                       failure_code, failure_detail, retryable, updated_at
                from idempotency_keys
                where user_id = ? and idem_key = ?
                """,
                (rs, i) -> new Row(
                        rs.getObject("user_id", UUID.class),
                        rs.getString("idem_key"),
                        rs.getString("request_hash"),
                        rs.getString("state"),
                        rs.getObject("transfer_id", UUID.class),
                        (Integer) rs.getObject("response_status"),
                        rs.getString("failure_code"),
                        rs.getString("failure_detail"),
                        rs.getBoolean("retryable"),
                        rs.getTimestamp("updated_at").toInstant()),
                userId, key);
        return rows.stream().findFirst();
    }

    /** Joins the caller's transaction: the transfer and idempotency completion commit together. */
    public void complete(UUID userId, String key, UUID transferId, int responseStatus) {
        int updated = jdbc.update("""
                update idempotency_keys
                set state = 'COMPLETED', transfer_id = ?, response_status = ?,
                    failure_code = null, failure_detail = null, retryable = false, updated_at = now()
                where user_id = ? and idem_key = ? and state = 'RESERVED'
                """, transferId, responseStatus, userId, key);
        if (updated != 1) {
            throw new IllegalStateException("Idempotency reservation is no longer active");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(UUID userId, String key, int responseStatus, String code, String detail,
                     boolean retryable) {
        jdbc.update("""
                update idempotency_keys
                set state = 'FAILED', response_status = ?, failure_code = ?, failure_detail = ?,
                    retryable = ?, updated_at = now()
                where user_id = ? and idem_key = ? and state = 'RESERVED'
                """, responseStatus, code, detail, retryable, userId, key);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean reopen(UUID userId, String key) {
        int updated = jdbc.update("""
                update idempotency_keys
                set state = 'RESERVED', retryable = false, failure_code = null,
                    failure_detail = null, response_status = null, updated_at = now()
                where user_id = ? and idem_key = ? and state = 'FAILED' and retryable = true
                """, userId, key);
        return updated == 1;
    }
}
