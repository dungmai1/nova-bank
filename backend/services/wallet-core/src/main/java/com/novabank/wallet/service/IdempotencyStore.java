package com.novabank.wallet.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.wallet.error.FenceLostException;

/**
 * Idempotency reservation happens before any remote call, so a retry with the same key can
 * never move money twice. The row is completed atomically with the transfer in the executor
 * transaction; failures store a replayable problem response.
 *
 * <p>Every reservation carries a fence token. Reserve, reopen and reclaim each issue a fresh one,
 * and only the holder of the current token can complete or fail the row. That is what lets a
 * reservation abandoned by a dead process be reclaimed after a threshold while a request that is
 * merely slow still cannot commit: its token is stale, its update matches no row, and the money
 * transaction it is inside rolls back.
 */
@Repository
public class IdempotencyStore {

    /**
     * A retry of a failed retryable key waits this long before it may take the key over: the client
     * gets the original failure back until then, so a burst of retries cannot turn one failure into
     * a burst of attempts against Identity and Fraud. Compared in SQL, on the database clock.
     */
    private static final Duration RETRY_COOL_DOWN = Duration.ofSeconds(30);

    private final JdbcTemplate jdbc;
    private final Duration reclaimAfter;

    public IdempotencyStore(JdbcTemplate jdbc,
                            @Value("${nova.wallet.idempotency.reclaim-after:5m}") Duration reclaimAfter) {
        this.jdbc = jdbc;
        this.reclaimAfter = reclaimAfter;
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
            UUID fenceToken,
            Instant updatedAt
    ) {
    }

    public record Reservation(boolean inserted, Row row) {
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Reservation reserve(UUID userId, String key, String requestHash) {
        int inserted = jdbc.update("""
                insert into idempotency_keys
                    (user_id, idem_key, request_hash, state, retryable, fence_token, created_at, updated_at)
                values (?, ?, ?, 'RESERVED', false, gen_random_uuid(), now(), now())
                on conflict (user_id, idem_key) do nothing
                """, userId, key, requestHash);
        Row row = find(userId, key)
                .orElseThrow(() -> new IllegalStateException("Idempotency reservation disappeared"));
        return new Reservation(inserted == 1, row);
    }

    public Optional<Row> find(UUID userId, String key) {
        List<Row> rows = jdbc.query("""
                select user_id, idem_key, request_hash, state, transfer_id, response_status,
                       failure_code, failure_detail, retryable, fence_token, updated_at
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
                        rs.getObject("fence_token", UUID.class),
                        rs.getTimestamp("updated_at").toInstant()),
                userId, key);
        return rows.stream().findFirst();
    }

    /**
     * Joins the caller's transaction: the transfer and idempotency completion commit together.
     * The fence token must still be the one this request was given.
     */
    public void complete(UUID userId, String key, UUID transferId, int responseStatus, UUID fenceToken) {
        int updated = jdbc.update("""
                update idempotency_keys
                set state = 'COMPLETED', transfer_id = ?, response_status = ?,
                    failure_code = null, failure_detail = null, retryable = false, updated_at = now()
                where user_id = ? and idem_key = ? and state = 'RESERVED' and fence_token = ?
                """, transferId, responseStatus, userId, key, fenceToken);
        if (updated != 1) {
            throw new FenceLostException("Idempotency reservation is no longer held by this request");
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(UUID userId, String key, int responseStatus, String code, String detail,
                     boolean retryable, UUID fenceToken) {
        jdbc.update("""
                update idempotency_keys
                set state = 'FAILED', response_status = ?, failure_code = ?, failure_detail = ?,
                    retryable = ?, updated_at = now()
                where user_id = ? and idem_key = ? and state = 'RESERVED' and fence_token = ?
                """, responseStatus, code, detail, retryable, userId, key, fenceToken);
    }

    /**
     * Re-opens a key whose previous attempt failed retryably: it becomes RESERVED again for this
     * request with a fresh fence token. Empty when another request already owns the key, or when
     * the failure is younger than the cool-down.
     *
     * <p>The cool-down is part of the UPDATE, so the database clock alone decides, against the row
     * as it is when the statement runs: a caller holding a stale read cannot reopen early.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UUID> reopen(UUID userId, String key) {
        return rotate("""
                update idempotency_keys
                set state = 'RESERVED', retryable = false, failure_code = null,
                    failure_detail = null, response_status = null, fence_token = gen_random_uuid(),
                    updated_at = now()
                where user_id = ? and idem_key = ? and state = 'FAILED' and retryable = true
                  and updated_at <= now() - make_interval(secs => ?)
                returning fence_token
                """, userId, key, RETRY_COOL_DOWN.toMillis() / 1000.0);
    }

    /**
     * Takes over a RESERVED row nobody can still own: one conditional UPDATE that both checks the
     * age and rotates the token, so of several reattempts exactly one wins and the old holder's
     * token stops matching. Empty means the row is not abandonable (still fresh, or already
     * completed or failed by its holder).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UUID> reclaim(UUID userId, String key) {
        return rotate("""
                update idempotency_keys
                set fence_token = gen_random_uuid(), updated_at = now()
                where user_id = ? and idem_key = ? and state = 'RESERVED'
                  and updated_at <= now() - make_interval(secs => ?)
                returning fence_token
                """, userId, key, reclaimAfter.toMillis() / 1000.0);
    }

    private Optional<UUID> rotate(String sql, Object... args) {
        List<UUID> tokens = jdbc.query(sql, (rs, i) -> rs.getObject(1, UUID.class), args);
        return tokens.stream().findFirst();
    }
}
