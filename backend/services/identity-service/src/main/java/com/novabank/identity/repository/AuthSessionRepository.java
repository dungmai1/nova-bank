package com.novabank.identity.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.novabank.identity.domain.AuthSession;
import com.novabank.identity.domain.RevokedReason;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    Optional<AuthSession> findByRefreshTokenHash(String refreshTokenHash);

    /**
     * Revokes one row that is still active: the cap's way out, and logout. A row that was revoked
     * behind the caller's read keeps its reason, because this statement only touches a live row.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AuthSession s set s.revokedAt = :now, s.revokedReason = :reason "
            + "where s.id = :id and s.revokedAt is null")
    int revokeIfActive(@Param("id") UUID id, @Param("now") Instant now,
                       @Param("reason") RevokedReason reason);

    /**
     * Rotation is one conditional UPDATE, so of two refreshes of the same token exactly one gets
     * the row: the other waits on the row lock, re-reads it as revoked and returns 0. It records the
     * session the token was exchanged for in the same statement, so a later grace hit can see
     * whether that successor still works.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AuthSession s set s.revokedAt = :now, s.revokedReason = :reason, "
            + "s.successorId = :successorId where s.id = :id and s.revokedAt is null")
    int rotateIfActive(@Param("id") UUID id, @Param("now") Instant now,
                       @Param("reason") RevokedReason reason, @Param("successorId") UUID successorId);

    /**
     * One rotation buys one sibling: the claim is a conditional UPDATE, so of two replays inside
     * one grace window exactly one is served and the other sees 0 and is reuse.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AuthSession s set s.graceUsedAt = :now where s.id = :id and s.graceUsedAt is null")
    int claimGrace(@Param("id") UUID id, @Param("now") Instant now);

    /**
     * Reuse: nothing the user still holds may survive. Already revoked rows keep their reason, and a
     * row past its expiry is not held any more: it keeps its history too.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AuthSession s set s.revokedAt = :now, s.revokedReason = :reason "
            + "where s.userId = :userId and s.revokedAt is null and s.expiresAt > :now")
    int revokeAllActiveForUser(@Param("userId") UUID userId, @Param("now") Instant now,
                               @Param("reason") RevokedReason reason);

    /** The sessions that still work, oldest first: the cap revokes from the front. */
    @Query("select s from AuthSession s where s.userId = :userId and s.revokedAt is null "
            + "and s.expiresAt > :now order by s.createdAt asc, s.id asc")
    List<AuthSession> findActiveOldestFirst(@Param("userId") UUID userId, @Param("now") Instant now);

    /** Only expired rows go: a revoked session inside its lifetime is still evidence of reuse. */
    @Modifying
    @Query("delete from AuthSession s where s.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
