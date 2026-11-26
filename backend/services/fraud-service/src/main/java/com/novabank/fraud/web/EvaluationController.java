package com.novabank.fraud.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.novabank.fraud.config.FraudProperties;
import com.novabank.fraud.service.EvaluationStore;
import com.novabank.fraud.service.FraudRuleEngine;
import com.novabank.fraud.web.dto.EvaluationDtos.EvaluationRequest;
import com.novabank.fraud.web.dto.EvaluationDtos.EvaluationResponse;
import com.novabank.fraud.web.dto.EvaluationDtos.RulesView;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/internal/v1")
public class EvaluationController {

    private final FraudRuleEngine ruleEngine;
    private final EvaluationStore store;
    private final FraudProperties properties;

    public EvaluationController(FraudRuleEngine ruleEngine, EvaluationStore store, FraudProperties properties) {
        this.ruleEngine = ruleEngine;
        this.store = store;
        this.properties = properties;
    }

    @PostMapping("/evaluations")
    public EvaluationResponse evaluate(@Valid @RequestBody EvaluationRequest request) {
        var evaluation = ruleEngine.evaluate(request);
        store.save(evaluation);
        return EvaluationResponse.from(evaluation);
    }

    @GetMapping("/evaluations/{evaluationId}")
    public EvaluationResponse get(@PathVariable UUID evaluationId) {
        var evaluation = store.get(evaluationId);
        if (evaluation == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evaluation not found");
        }
        return EvaluationResponse.from(evaluation);
    }

    @GetMapping("/rules")
    public RulesView rules() {
        return new RulesView(
                properties.blockAmountThreshold().toPlainString(),
                properties.flagAmountThreshold().toPlainString(),
                properties.newRecipientFlagAmount().toPlainString(),
                properties.nightFlagAmount().toPlainString(),
                properties.newAccountFlagAmount().toPlainString(),
                properties.newAccountDays(),
                properties.blockTransfersLast10Minutes(),
                properties.blockDistinctRecipients24h(),
                properties.nightStartHour(),
                properties.nightEndHour(),
                properties.zone().getId());
    }
}
