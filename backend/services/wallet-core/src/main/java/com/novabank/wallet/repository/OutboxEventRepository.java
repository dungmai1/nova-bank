package com.novabank.wallet.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

import com.novabank.wallet.domain.OutboxEvent;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * SKIP LOCKED lets multiple publisher instances drain the outbox without double-publishing.
     * PENDING rows are the only ones we retry; FAILED rows are parked for operational tooling.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("select e from OutboxEvent e where e.status = 'PENDING' order by e.createdAt asc")
    List<OutboxEvent> findPending(Pageable pageable);
}
