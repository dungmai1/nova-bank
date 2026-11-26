package com.novabank.fraud.service;

import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.springframework.stereotype.Component;

import com.novabank.fraud.domain.Evaluation;

/** Short-lived in-memory audit trail; a production build would persist evaluations. */
@Component
public class EvaluationStore {

    private static final int MAX_ENTRIES = 10_000;

    private final ConcurrentHashMap<UUID, Evaluation> evaluations = new ConcurrentHashMap<>();
    private final Queue<UUID> order = new ConcurrentLinkedQueue<>();

    public void save(Evaluation evaluation) {
        evaluations.put(evaluation.evaluationId(), evaluation);
        order.add(evaluation.evaluationId());
        while (evaluations.size() > MAX_ENTRIES && !order.isEmpty()) {
            evaluations.remove(order.poll());
        }
    }

    public Evaluation get(UUID id) {
        return evaluations.get(id);
    }

    public int size() {
        return evaluations.size();
    }
}
