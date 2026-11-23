package com.novabank.wallet.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.novabank.wallet.config.WalletProperties;
import com.novabank.wallet.domain.Direction;
import com.novabank.wallet.error.ApiException;
import com.novabank.wallet.repository.WalletRepository;
import com.novabank.wallet.web.dto.TransactionDtos.Totals;
import com.novabank.wallet.web.dto.TransactionDtos.TransactionItem;
import com.novabank.wallet.web.dto.TransactionDtos.TransactionListResponse;

/**
 * Read model for the customer transaction history. The ledger is the source of truth, so
 * deposits and opening balances appear alongside transfers, each with its running balance.
 *
 * <p>Filters are appended only when present: a bare {@code ? is null} makes PostgreSQL
 * refuse to infer the parameter type.
 */
@Service
public class TransactionQueryService {

    private static final String SELECT_COLUMNS = """
            select l.id, l.transfer_id, l.direction, l.amount, l.balance_after, l.description, l.created_at,
                   t.reference, t.note, t.flagged,
                   case when l.direction = 'DEBIT' then t.recipient_user_id  else t.sender_user_id  end as cp_user_id,
                   case when l.direction = 'DEBIT' then t.recipient_name     else t.sender_name     end as cp_name,
                   case when l.direction = 'DEBIT' then t.recipient_phone    else t.sender_phone    end as cp_phone
            from ledger_entries l
            join wallets w        on w.id = l.wallet_id
            left join transfers t on t.id = l.transfer_id
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final WalletRepository wallets;
    private final WalletProperties properties;

    public TransactionQueryService(NamedParameterJdbcTemplate jdbc, WalletRepository wallets,
                                   WalletProperties properties) {
        this.jdbc = jdbc;
        this.wallets = wallets;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public TransactionListResponse list(UUID userId, TransactionFilter filter) {
        requireOwnedWallet(userId, filter.walletId());

        MapSqlParameterSource params = params(userId, filter);
        List<TransactionMapper.Row> rows = jdbc.query(
                SELECT_COLUMNS + where(filter, true) + " order by l.id desc limit :limit",
                params.addValue("limit", filter.limit()), this::mapRow);

        List<TransactionItem> items = rows.stream()
                .map(row -> TransactionMapper.toItem(row, properties.currency()))
                .toList();

        Totals totals = jdbc.queryForObject("""
                select coalesce(sum(case when l.direction = 'CREDIT' then l.amount else 0 end), 0) as incoming,
                       coalesce(sum(case when l.direction = 'DEBIT'  then l.amount else 0 end), 0) as outgoing,
                       count(*) as total
                from ledger_entries l
                join wallets w on w.id = l.wallet_id
                """ + where(filter, false), params, (rs, rowNum) -> new Totals(
                rs.getBigDecimal("incoming"), rs.getBigDecimal("outgoing"), rs.getLong("total")));
        if (totals == null) {
            totals = new Totals(BigDecimal.ZERO, BigDecimal.ZERO, 0);
        }

        BigDecimal opening = filter.from() == null ? BigDecimal.ZERO : openingBalance(userId, filter);
        BigDecimal closing = opening.add(totals.incoming()).subtract(totals.outgoing());

        return new TransactionListResponse(items, items.size(),
                TransactionMapper.nextCursor(items, filter.limit()), totals, opening, closing);
    }

    @Transactional(readOnly = true)
    public TransactionItem get(UUID userId, long entryId) {
        List<TransactionMapper.Row> rows = jdbc.query(
                SELECT_COLUMNS + " where l.id = :id and w.user_id = :userId",
                new MapSqlParameterSource("id", entryId).addValue("userId", userId), this::mapRow);
        return rows.stream()
                .findFirst()
                .map(row -> TransactionMapper.toItem(row, properties.currency()))
                .orElseThrow(() -> ApiException.notFound("transaction_not_found", "Transaction not found"));
    }

    private BigDecimal openingBalance(UUID userId, TransactionFilter filter) {
        StringBuilder sql = new StringBuilder("""
                select coalesce(sum(case when l.direction = 'CREDIT' then l.amount else -l.amount end), 0)
                from ledger_entries l
                join wallets w on w.id = l.wallet_id
                where w.user_id = :userId
                  and l.created_at < :from
                """);
        MapSqlParameterSource params = params(userId, filter).addValue("from", timestamp(filter.from()));
        if (filter.walletId() != null) {
            sql.append(" and l.wallet_id = :walletId");
            params.addValue("walletId", filter.walletId());
        }
        BigDecimal value = jdbc.queryForObject(sql.toString(), params, BigDecimal.class);
        return value == null ? BigDecimal.ZERO : value;
    }

    private void requireOwnedWallet(UUID userId, UUID walletId) {
        if (walletId == null) {
            return;
        }
        if (wallets.findByIdAndUserId(walletId, userId).isEmpty()) {
            throw ApiException.notFound("wallet_not_found", "Wallet not found");
        }
    }

    /** SQL fragment for the filters shared by rows and totals (never the cursor). */
    private static String where(TransactionFilter filter, boolean withCursor) {
        StringBuilder sql = new StringBuilder(" where w.user_id = :userId");
        if (withCursor && filter.cursor() != null) {
            sql.append(" and l.id < :cursor");
        }
        if (filter.from() != null) {
            sql.append(" and l.created_at >= :from");
        }
        if (filter.to() != null) {
            sql.append(" and l.created_at < :to");
        }
        if (filter.direction() != null) {
            sql.append(" and l.direction = :direction");
        }
        if (filter.walletId() != null) {
            sql.append(" and l.wallet_id = :walletId");
        }
        return sql.toString();
    }

    private static MapSqlParameterSource params(UUID userId, TransactionFilter filter) {
        MapSqlParameterSource params = new MapSqlParameterSource("userId", userId);
        if (filter.cursor() != null) {
            params.addValue("cursor", filter.cursor());
        }
        if (filter.from() != null) {
            params.addValue("from", timestamp(filter.from()));
        }
        if (filter.to() != null) {
            params.addValue("to", timestamp(filter.to()));
        }
        if (filter.direction() != null) {
            params.addValue("direction", filter.direction().name());
        }
        if (filter.walletId() != null) {
            params.addValue("walletId", filter.walletId());
        }
        return params;
    }

    private static Timestamp timestamp(java.time.Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private TransactionMapper.Row mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new TransactionMapper.Row(
                rs.getLong("id"),
                rs.getObject("transfer_id", UUID.class),
                Direction.valueOf(rs.getString("direction")),
                rs.getBigDecimal("amount"),
                rs.getBigDecimal("balance_after"),
                rs.getString("description"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getString("reference"),
                rs.getString("note"),
                rs.getBoolean("flagged"),
                rs.getObject("cp_user_id", UUID.class),
                rs.getString("cp_name"),
                rs.getString("cp_phone"));
    }
}
