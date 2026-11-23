package com.novabank.wallet.web.dto;

import java.math.BigDecimal;
import java.util.List;

public final class DashboardDtos {

    private DashboardDtos() {
    }

    public record SpendingPoint(String period, String label, BigDecimal income, BigDecimal expense) {
    }

    public record SpendingResponse(String range, List<SpendingPoint> points, String currency) {
    }
}
