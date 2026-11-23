package com.novabank.wallet.service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.error.ApiException;
import com.novabank.wallet.web.dto.DashboardDtos.SpendingPoint;
import com.novabank.wallet.web.dto.DashboardDtos.SpendingResponse;

@Service
public class SpendingService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("dd/MM");

    private final JdbcTemplate jdbc;
    private final WalletProperties properties;

    public SpendingService(JdbcTemplate jdbc, WalletProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public SpendingResponse spending(UUID userId, String range) {
        Range resolved = Range.parse(range);
        LocalDateTime start = resolved.start();
        String bucket = resolved.bucket();

        // The ledger is the source of truth: deposits and opening balances count as income.
        String sql = """
                select date_trunc(cast(? as text), l.created_at at time zone cast(? as text)) as bucket,
                       coalesce(sum(case when l.direction = 'CREDIT' then l.amount else 0 end), 0) as income,
                       coalesce(sum(case when l.direction = 'DEBIT' then l.amount else 0 end), 0) as expense
                from ledger_entries l
                join wallets w on w.id = l.wallet_id
                where w.user_id = ?
                  and l.created_at >= ?
                group by 1
                order by 1
                """;

        Map<LocalDateTime, SpendingPoint> byBucket = new LinkedHashMap<>();
        jdbc.query(sql, rs -> {
            LocalDateTime key = rs.getObject("bucket", LocalDateTime.class);
            byBucket.put(key, new SpendingPoint(
                    key.toLocalDate().toString(),
                    resolved.label(key),
                    rs.getBigDecimal("income"),
                    rs.getBigDecimal("expense")));
        }, bucket, ZONE.getId(), userId, java.sql.Timestamp.from(start.atZone(ZONE).toInstant()));

        List<SpendingPoint> points = new ArrayList<>();
        LocalDateTime cursor = start;
        LocalDateTime now = LocalDateTime.now(ZONE);
        while (!cursor.isAfter(now)) {
            SpendingPoint existing = byBucket.get(cursor);
            points.add(existing != null ? existing
                    : new SpendingPoint(cursor.toLocalDate().toString(), resolved.label(cursor),
                            BigDecimal.ZERO, BigDecimal.ZERO));
            cursor = resolved.next(cursor);
        }
        return new SpendingResponse(range, points, properties.currency());
    }

    private record Range(String bucket, LocalDateTime start) {

        static Range parse(String range) {
            String value = range == null ? "7d" : range.toLowerCase();
            LocalDate today = LocalDate.now(ZONE);
            return switch (value) {
                case "7d" -> new Range("day", today.minusDays(6).atStartOfDay());
                case "30d" -> new Range("week", today.minusDays(29)
                        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay());
                case "3m" -> new Range("month", today.minusMonths(2).withDayOfMonth(1).atStartOfDay());
                case "12m" -> new Range("month", today.minusMonths(11).withDayOfMonth(1).atStartOfDay());
                default -> throw ApiException.badRequest("invalid_range",
                        "range must be one of 7d, 30d, 3m, 12m");
            };
        }

        String label(LocalDateTime bucketStart) {
            return switch (bucket) {
                case "day" -> DAY_LABEL.format(bucketStart);
                case "week" -> "Tuần " + bucketStart.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
                default -> "Tháng " + bucketStart.getMonthValue();
            };
        }

        LocalDateTime next(LocalDateTime cursor) {
            return switch (bucket) {
                case "day" -> cursor.plusDays(1);
                case "week" -> cursor.plusWeeks(1);
                default -> cursor.plusMonths(1);
            };
        }
    }
}
