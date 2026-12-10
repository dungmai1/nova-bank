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
     * Rotation is one conditional UPDATE, so of two refreshes of the same token exactly one gets
     * the row: the other waits on the row lock, re-reads it as revoked and returns 0.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AuthSession s set s.revokedAt = :now, s.revokedReason = :reason "
            + "where s.id = :id and s.revokedAt is null")
    int revokeIfActive(@Param("id") UUID id, @Param("now") Instant now,
                       @Param("reason") RevokedReason reason);

    /** Reuse: nothing the user still holds may survive. Already revoked rows keep their reason. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update AuthSession s set s.revokedAt = :now, s.revokedReason = :reason "
            + "where s.userId = :userId and s.revokedAt is null")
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
