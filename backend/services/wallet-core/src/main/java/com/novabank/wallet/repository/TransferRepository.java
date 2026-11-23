package com.novabank.wallet.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.novabank.wallet.domain.Transfer;
import com.novabank.wallet.domain.TransferStatus;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    @Query("""
            select t from Transfer t
            where t.id = :id and (t.senderUserId = :userId or t.recipientUserId = :userId)
            """)
    Optional<Transfer> findVisibleToUser(@Param("id") UUID id, @Param("userId") UUID userId);

    @Query("""
            select t from Transfer t
            where t.senderUserId = :userId or t.recipientUserId = :userId
            order by t.completedAt desc
            """)
    List<Transfer> findRecentForUser(@Param("userId") UUID userId, Pageable pageable);

    long countBySenderUserIdAndCreatedAtAfter(UUID senderUserId, Instant after);

    @Query("""
            select count(distinct t.recipientUserId) from Transfer t
            where t.senderUserId = :senderUserId
              and t.createdAt >= :after
              and t.status = com.novabank.wallet.domain.TransferStatus.COMPLETED
            """)
    long countDistinctRecipientsAfter(@Param("senderUserId") UUID senderUserId, @Param("after") Instant after);

    @Query("""
            select count(t) > 0 from Transfer t
            where t.senderUserId = :senderUserId and t.recipientUserId = :recipientUserId
              and t.status = com.novabank.wallet.domain.TransferStatus.COMPLETED
            """)
    boolean existsCompletedBetween(@Param("senderUserId") UUID senderUserId,
                                   @Param("recipientUserId") UUID recipientUserId);

    @Query("""
            select count(t) from Transfer t
            where t.senderUserId = :userId and t.createdAt >= :after
              and t.status = :status
            """)
    long countBySenderAndPeriod(@Param("userId") UUID userId, @Param("after") Instant after,
                                @Param("status") TransferStatus status);
}
