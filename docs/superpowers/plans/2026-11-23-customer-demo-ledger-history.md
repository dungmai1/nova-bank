# Lịch sử giao dịch từ sổ cái — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Khách hàng thấy mọi biến động tiền (chuyển đi, nhận về, nạp tiền, số dư ban đầu) trong một API lịch sử đọc từ `ledger_entries`, kèm số dư sau giao dịch và sao kê đối chiếu được với số dư ví.

**Architecture:** Thêm một read model chỉ đọc trong wallet-core (`TransactionQueryService` + `TransactionController`) join `wallets → ledger_entries → transfers`; không thêm bảng, không đổi đường ghi tiền. Dashboard spending chuyển sang cùng nguồn. Frontend chuyển 7 file từ `/api/v1/transfers` sang `/api/v1/transactions`; response chuyển tiền chỉ thêm `transactionId` để biên lai mở được chi tiết.

**Tech Stack:** Java 21 · Spring Boot 4.2 (webmvc, JdbcTemplate) · PostgreSQL 16 · JUnit 5 + AssertJ + Mockito · Next.js 16 · TypeScript.

**Spec:** `docs/superpowers/specs/2026-11-23-customer-demo-ledger-history-design.md`

## Global Constraints

- Chỉ VND; `currency` lấy từ `WalletProperties.currency()`.
- **Không** thêm bảng, **không** migration, **không** thêm dependency.
- Không đổi hành vi đường ghi tiền (debit/credit/ledger/outbox). Ngoại lệ duy nhất: `TransactionResponse` thêm `transactionId` và câu mặc định của `WalletService.internalCredit` đổi thành `"Nạp tiền vào tài khoản"`.
- Mọi endpoint lấy `user_id` từ `@RequestAttribute(GatewayGuardFilter.ATTR_USER_ID)`; không tin header client.
- Dòng sổ cái không có transfer: `status = "COMPLETED"`, `flagged = false`, `reference = "DEP-<id 8 chữ số>"`, đối tác `NOVA BANK`, `phone = ""`, `type = "DEPOSIT"`.
- `direction` chỉ lọc dòng + `totals`; không lọc `openingBalance`/`closingBalance`.
- `openingBalance`/`closingBalance` luôn trả; không có `from` thì `openingBalance = 0`.
- UI copy tiếng Việt; id giao dịch serialize dạng chuỗi.
- Sau mỗi lần sửa backend phải restart trước khi chạy smoke: `./scripts/stop.sh && ./scripts/dev.sh`.
- Giữ nguyên `/api/v1/transfers` (không xoá endpoint, không đổi response ngoài `transactionId`).

## Review Focus

1. **Dòng nạp tiền bị hiển thị là thất bại.** `status` null/khác `COMPLETED` biến chip thành đỏ "Thất bại" ở 4 màn hình — `TransactionMapperTest` phải khẳng định `COMPLETED`.
2. **Sao kê không đối chiếu được.** `closingBalance` phải bằng tổng số dư ví khi lấy toàn bộ; smoke assert đẳng thức này.
3. **Rò dữ liệu người khác.** Chi tiết và `walletId` của người khác phải 404/không lộ; smoke assert.
4. **Phân trang trùng/thiếu dòng.** Khi có giao dịch mới chen vào, trang 2 không được lặp id trang 1 — test `nextCursor` + smoke so id hai trang.
5. **Id dạng chuỗi.** Route `/transactions/[id]` nhận chuỗi; JSON trả chuỗi; smoke assert `type=="string"`, `npm run build` phải xanh.

## File Structure

**Backend (wallet-core)** — mỗi file một trách nhiệm:

| File | Trách nhiệm |
|---|---|
| `.../web/dto/TransactionDtos.java` (tạo) | `TransactionItem`, `Counterparty`, `Totals`, `TransactionListResponse` |
| `.../service/TransactionFilter.java` (tạo) | Parse + validate query param, không I/O |
| `.../service/TransactionMapper.java` (tạo) | `Row` → `TransactionItem`, sinh reference, tính `nextCursor` |
| `.../service/TransactionQueryService.java` (tạo) | Hai truy vấn SQL của list + một của detail |
| `.../web/TransactionController.java` (tạo) | HTTP mapping |
| `.../service/TransferExecutor.java` (sửa) | Trả `Result(transfer, transactionId)` |
| `.../service/TransferService.java` (sửa) | Điền `transactionId` vào response |
| `.../repository/LedgerEntryRepository.java` (sửa) | `findByTransferIdAndWalletId` |
| `.../service/SpendingService.java` (sửa) | Đọc `ledger_entries` |
| `.../error/GlobalExceptionHandler.java` × 2 service (sửa) | 405 |
| `services/api-gateway/src/main/resources/application.yml` (sửa) | Route `/api/v1/transactions/**` |

**Frontend:** `lib/api.ts` (types + 2 method), 7 file trang đã liệt kê ở spec §5.5.

**Tests:** `TransactionFilterTest`, `TransactionMapperTest`, `GlobalExceptionHandlerTest` × 2, cập nhật `TransferServiceTest`, `backend/scripts/smoke-test.sh`.

---

### Task 1: Trả 405 thay vì 500 cho HTTP method không hỗ trợ

**Files:**
- Modify: `backend/services/identity-service/src/main/java/com/novabank/identity/error/GlobalExceptionHandler.java`
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/error/GlobalExceptionHandler.java`
- Test: `backend/services/identity-service/src/test/java/com/novabank/identity/error/GlobalExceptionHandlerTest.java` (tạo)
- Test: `backend/services/wallet-core/src/test/java/com/novabank/wallet/error/GlobalExceptionHandlerTest.java` (tạo)

**Interfaces:**
- Consumes: không.
- Produces: `ResponseEntity<ProblemDetail> handleMethodNotSupported(HttpRequestMethodNotSupportedException)` trong cả hai handler, trả 405 với `problem.setProperty("code", "method_not_allowed")`.

- [ ] **Step 1: Viết test fail (identity)**

```java
package com.novabank.identity.error;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void unsupportedMethodIs405Not500() {
        ResponseEntity<org.springframework.http.ProblemDetail> response =
                handler.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("PATCH"));
        assertThat(response.getStatusCode().value()).isEqualTo(405);
        assertThat(response.getBody().getProperties()).containsEntry("code", "method_not_allowed");
    }
}
```

- [ ] **Step 2: Chạy test, thấy fail**

Run: `cd backend && ./mvnw -q -pl services/identity-service test -Dtest=GlobalExceptionHandlerTest`
Expected: FAIL — `cannot find symbol: method handleMethodNotSupported`.

- [ ] **Step 3: Thêm handler vào `identity .../error/GlobalExceptionHandler.java`**

Thêm import `org.springframework.web.HttpRequestMethodNotSupportedException` và method (đặt **trước** `@ExceptionHandler(Exception.class)`):

```java
@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
public ResponseEntity<ProblemDetail> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.METHOD_NOT_ALLOWED,
            "HTTP method " + ex.getMethod() + " is not supported for this resource");
    problem.setProperty("code", "method_not_allowed");
    return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(problem);
}
```

- [ ] **Step 4: Chạy lại test, thấy pass**

Run: `cd backend && ./mvnw -q -pl services/identity-service test -Dtest=GlobalExceptionHandlerTest`
Expected: PASS, `Tests run: 1`.

- [ ] **Step 5: Lặp lại cho wallet-core**

Copy test y hệt vào `wallet-core/src/test/java/com/novabank/wallet/error/GlobalExceptionHandlerTest.java` (package `com.novabank.wallet.error`), thêm cùng method vào wallet handler. Lưu ý: `handleUnexpected` của wallet set thêm `retryable`; bản 405 **không** set `retryable`.

Run: `cd backend && ./mvnw -q -pl services/wallet-core test -Dtest=GlobalExceptionHandlerTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add backend/services/identity-service/src backend/services/wallet-core/src
git commit -m "fix(backend): return 405 instead of 500 for unsupported HTTP methods"
```

---

### Task 2: API lịch sử giao dịch đọc từ sổ cái

**Files:**
- Create: `backend/services/wallet-core/src/main/java/com/novabank/wallet/web/dto/TransactionDtos.java`
- Create: `backend/services/wallet-core/src/main/java/com/novabank/wallet/service/TransactionFilter.java`
- Create: `backend/services/wallet-core/src/main/java/com/novabank/wallet/service/TransactionMapper.java`
- Create: `backend/services/wallet-core/src/main/java/com/novabank/wallet/service/TransactionQueryService.java`
- Create: `backend/services/wallet-core/src/main/java/com/novabank/wallet/web/TransactionController.java`
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/repository/WalletRepository.java` (thêm `findByIdAndUserId`)
- Modify: `backend/services/api-gateway/src/main/resources/application.yml` (route `wallet-core`)
- Modify: `backend/scripts/smoke-test.sh`
- Test: `backend/services/wallet-core/src/test/java/com/novabank/wallet/service/TransactionFilterTest.java` (tạo)
- Test: `backend/services/wallet-core/src/test/java/com/novabank/wallet/service/TransactionMapperTest.java` (tạo)

**Interfaces:**
- Consumes: `GatewayGuardFilter.ATTR_USER_ID`, `Direction` (DEBIT/CREDIT), `ApiException.badRequest`, `WalletRepository`, `WalletProperties.currency()`.
- Produces:
  - `record TransactionFilter(int limit, Long cursor, Direction direction, Instant from, Instant to, UUID walletId)` với `static TransactionFilter parse(Integer limit, String cursor, String direction, Instant from, Instant to, UUID walletId)`.
  - `final class TransactionMapper` với `record Row(long id, UUID transferId, Direction direction, BigDecimal amount, BigDecimal balanceAfter, String description, Instant createdAt, String reference, String note, UUID counterpartyUserId, String counterpartyName, String counterpartyPhone)` (không có `transferStatus`: mọi transfer được lưu đều `COMPLETED`), `static TransactionItem toItem(Row row)`, `static String nextCursor(List<TransactionItem> items, int limit)`.
  - `TransactionListResponse list(UUID userId, TransactionFilter filter)` trong `TransactionQueryService`.
  - `GET /api/v1/transactions` (controller).

- [ ] **Step 1: Viết test fail cho filter**

```java
package com.novabank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.novabank.wallet.domain.Direction;
import com.novabank.wallet.error.ApiException;

class TransactionFilterTest {

    private static String codeOf(Throwable t) {
        return ((ApiException) t).getCode();
    }

    @Test
    void defaultsTo20AndNoFilters() {
        TransactionFilter f = TransactionFilter.parse(null, null, null, null, null, null);
        assertThat(f.limit()).isEqualTo(20);
        assertThat(f.cursor()).isNull();
        assertThat(f.direction()).isNull();
        assertThat(f.from()).isNull();
    }

    @Test
    void mapsOutgoingToDebitAndIncomingToCredit() {
        assertThat(TransactionFilter.parse(null, null, "OUTGOING", null, null, null).direction())
                .isEqualTo(Direction.DEBIT);
        assertThat(TransactionFilter.parse(null, null, "INCOMING", null, null, null).direction())
                .isEqualTo(Direction.CREDIT);
    }

    @Test
    void rejectsUnknownDirection() {
        assertThatThrownBy(() -> TransactionFilter.parse(null, null, "SIDEWAYS", null, null, null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_direction"));
    }

    @Test
    void rejectsLimitOutside1To100() {
        assertThatThrownBy(() -> TransactionFilter.parse(0, null, null, null, null, null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_limit"));
        assertThatThrownBy(() -> TransactionFilter.parse(101, null, null, null, null, null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_limit"));
    }

    @Test
    void rejectsNonNumericCursor() {
        assertThatThrownBy(() -> TransactionFilter.parse(null, "abc", null, null, null, null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_cursor"));
    }

    @Test
    void rejectsInvertedDateRange() {
        assertThatThrownBy(() -> TransactionFilter.parse(null, null, null,
                Instant.parse("2026-11-23T00:00:00Z"), Instant.parse("2026-11-01T00:00:00Z"), null))
                .satisfies(t -> assertThat(codeOf(t)).isEqualTo("invalid_date_range"));
    }
}
```

- [ ] **Step 2: Chạy test, thấy fail**

Run: `cd backend && ./mvnw -q -pl services/wallet-core test -Dtest=TransactionFilterTest`
Expected: FAIL — `cannot find symbol: class TransactionFilter`.

- [ ] **Step 3: Tạo `TransactionFilter`**

```java
public record TransactionFilter(int limit, Long cursor, Direction direction, Instant from, Instant to,
                                UUID walletId) {

    public static TransactionFilter parse(Integer limit, String cursor, String direction,
                                          Instant from, Instant to, UUID walletId) { ... }
}
```

Quy tắc trong `parse`: `limit == null → 20`; `< 1 || > 100` → `badRequest("invalid_limit", ...)`; `cursor` khác rỗng phải parse `Long` (lỗi → `invalid_cursor`), rỗng → `null`; direction `INCOMING → CREDIT`, `OUTGOING → DEBIT`, null → null, khác → `invalid_direction`; `from`/`to` cùng có và `from.isAfter(to)` → `invalid_date_range`.

- [ ] **Step 4: Chạy test filter, thấy pass**

Run: `cd backend && ./mvnw -q -pl services/wallet-core test -Dtest=TransactionFilterTest`
Expected: PASS, `Tests run: 6`.

- [ ] **Step 5: Viết test fail cho mapper**

```java
package com.novabank.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.novabank.wallet.domain.Direction;

class TransactionMapperTest {

    private static final UUID TRANSFER_ID = UUID.fromString("22222222-2222-4222-8222-000000000001");
    private static final UUID COUNTERPARTY = UUID.fromString("22222222-2222-4222-8222-000000000002");
    private static final Instant WHEN = Instant.parse("2026-11-23T08:30:12Z");

    private static TransactionMapper.Row transfer(Direction direction) {
        return new TransactionMapper.Row(1245L, TRANSFER_ID, direction, new BigDecimal("500000.00"),
                new BigDecimal("39500000.00"), "Chuyển tiền đến Trần Hùng", WHEN,
                "TRF2026112315301200042", "Tiền ăn", COUNTERPARTY, "Trần Hùng", "0901000002");
    }

    @Test
    void debitBecomesOutgoingTransfer() {
        var item = TransactionMapper.toItem(transfer(Direction.DEBIT));
        assertThat(item.id()).isEqualTo("1245");
        assertThat(item.type()).isEqualTo("TRANSFER");
        assertThat(item.direction()).isEqualTo("OUTGOING");
        assertThat(item.status()).isEqualTo("COMPLETED");
        assertThat(item.reference()).isEqualTo("TRF2026112315301200042");
        assertThat(item.counterparty().name()).isEqualTo("Trần Hùng");
        assertThat(item.completedAt()).isEqualTo(item.createdAt());
    }

    @Test
    void creditBecomesIncoming() {
        assertThat(TransactionMapper.toItem(transfer(Direction.CREDIT)).direction()).isEqualTo("INCOMING");
    }

    @Test
    void depositIsCompletedNovaBankWithoutPhone() {
        var row = new TransactionMapper.Row(9L, null, Direction.CREDIT, new BigDecimal("5000000.00"),
                new BigDecimal("44500000.00"), "Nạp tiền vào tài khoản", WHEN, null, null, null, null, null);
        var item = TransactionMapper.toItem(row);
        assertThat(item.type()).isEqualTo("DEPOSIT");
        assertThat(item.status()).isEqualTo("COMPLETED");
        assertThat(item.flagged()).isFalse();
        assertThat(item.reference()).isEqualTo("DEP-00000009");
        assertThat(item.counterparty().name()).isEqualTo("NOVA BANK");
        assertThat(item.counterparty().phone()).isEmpty();
        assertThat(item.counterparty().userId()).isNull();
        assertThat(item.note()).isNull();
        assertThat(item.description()).isEqualTo("Nạp tiền vào tài khoản");
    }

    @Test
    void nextCursorIsNullForPartialPage() {
        assertThat(TransactionMapper.nextCursor(
                List.of(TransactionMapper.toItem(transfer(Direction.DEBIT))), 20)).isNull();
    }

    @Test
    void nextCursorIsLastIdForFullPage() {
        assertThat(TransactionMapper.nextCursor(
                List.of(TransactionMapper.toItem(transfer(Direction.DEBIT))), 1)).isEqualTo("1245");
    }
}
```

- [ ] **Step 6: Chạy test mapper, thấy fail**

Run: `cd backend && ./mvnw -q -pl services/wallet-core test -Dtest=TransactionMapperTest`
Expected: FAIL — `cannot find symbol: class TransactionMapper`.

- [ ] **Step 7: Tạo DTO + mapper**

`TransactionDtos.java`:

```java
public final class TransactionDtos {
    public record Counterparty(UUID userId, String name, String phone) {}

    public record TransactionItem(String id, UUID transferId, String reference, String type,
                                  String direction, Counterparty counterparty, BigDecimal amount,
                                  String currency, BigDecimal balanceAfter, String status, boolean flagged,
                                  String note, String description, Instant createdAt, Instant completedAt) {}

    public record Totals(BigDecimal incoming, BigDecimal outgoing, long count) {}

    public record TransactionListResponse(List<TransactionItem> items, int count, String nextCursor,
                                          Totals totals, BigDecimal openingBalance,
                                          BigDecimal closingBalance) {}
}
```

`TransactionMapper.toItem`: `id = Long.toString(row.id())`; `type = transferId == null ? "DEPOSIT" : "TRANSFER"`; `direction = DEBIT ? "OUTGOING" : "INCOMING"`; `reference = transferId == null ? String.format("DEP-%08d", id) : row.reference()`; `status` luôn `"COMPLETED"` (mọi transfer được lưu đều `COMPLETED`; transfer thất bại không được lưu); counterparty deposit = `("NOVA BANK", "")`; `description = row.description()`; `completedAt = createdAt`.

- [ ] **Step 8: Chạy 2 test class, thấy pass**

Run: `cd backend && ./mvnw -q -pl services/wallet-core test -Dtest='TransactionFilterTest,TransactionMapperTest'`
Expected: PASS, `Tests run: 11`.

- [ ] **Step 9: Tạo service + controller**

`TransactionQueryService(JdbcTemplate jdbc, WalletRepository wallets, WalletProperties properties)`:

- Nếu `filter.walletId() != null` và `wallets.findById(walletId)` không thuộc `userId` → `ApiException.notFound("wallet_not_found", ...)`. (Thêm `findByIdAndUserId(UUID, UUID)` vào `WalletRepository`.)
- Câu select ở spec §5.1; `RowMapper` map sang `TransactionMapper.Row` (lấy `t.status` bằng `rs.getString("transfer_status")`).
- `totals`: aggregate cùng `where` (bỏ cursor) — `sum(case when direction='CREDIT' ... )` cho incoming, `DEBIT` cho outgoing, `count(*)`.
- `openingBalance`: nếu `from != null` thì tổng có dấu các bút toán `created_at < from` (không áp direction); nếu `from == null` thì `BigDecimal.ZERO`.
- `closingBalance = openingBalance + incoming - outgoing`.
- `currency` lấy từ `properties.currency()`.

`TransactionController`:

```java
@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {
    @GetMapping
    public TransactionListResponse list(
            @RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) UUID walletId) {
        return service.list(userId, TransactionFilter.parse(limit, cursor, direction, from, to, walletId));
    }
}
```

- [ ] **Step 10: Thêm route gateway**

Trong `application.yml` của `api-gateway`, predicate của route `wallet-core` thành:
`Path=/api/v1/wallets/**,/api/v1/transfers/**,/api/v1/dashboard/**,/api/v1/transactions/**`.

- [ ] **Step 11: Thêm assertion smoke (fail trước khi có code chạy)**

Trong `backend/scripts/smoke-test.sh`, đặt block dưới **ngay sau** `check "status" COMPLETED "$(json '.status')"` (lúc này đã có ≥ 2 bút toán để kiểm tra phân trang):

```bash
echo "==> Transaction history reads the ledger"
TX_LIST="$(curl -s "${GATEWAY}/api/v1/transactions?limit=5" -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "deposit is visible" "DEPOSIT" "$(printf '%s' "$TX_LIST" | jq -r '[.items[] | select(.type=="DEPOSIT")][0].type')"
check "deposit amount" "100000000" "$(printf '%s' "$TX_LIST" | jq -r '[.items[] | select(.type=="DEPOSIT")][0].amount | tonumber')"
check "id is a string" "string" "$(printf '%s' "$TX_LIST" | jq -r '.items[0].id | type')"
check "balance after is present" "true" "$(printf '%s' "$TX_LIST" | jq -r '.items[0].balanceAfter != null')"

TX_ALL="$(curl -s "${GATEWAY}/api/v1/transactions?limit=100" -H "Authorization: Bearer ${SENDER_TOKEN}")"
WALLET_TOTAL="$(curl -s "${GATEWAY}/api/v1/wallets" -H "Authorization: Bearer ${SENDER_TOKEN}" | jq -r '.totalBalance')"
check "closing reconciles with wallet total" "${WALLET_TOTAL}" "$(printf '%s' "$TX_ALL" | jq -r '.closingBalance')"
check "opening is zero without from" "0" "$(printf '%s' "$TX_ALL" | jq -r '.openingBalance | tonumber')"

TX_P1="$(curl -s "${GATEWAY}/api/v1/transactions?limit=1" -H "Authorization: Bearer ${SENDER_TOKEN}")"
CURSOR="$(printf '%s' "$TX_P1" | jq -r '.nextCursor')"
TX_P2="$(curl -s "${GATEWAY}/api/v1/transactions?limit=1&cursor=${CURSOR}" -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "page 2 does not repeat page 1" "true" "$(jq -n \
  --arg a "$(printf '%s' "$TX_P1" | jq -r '.items[0].id')" \
  --arg b "$(printf '%s' "$TX_P2" | jq -r '.items[0].id')" '$a != $b')"
check "invalid limit" 400 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/api/v1/transactions?limit=0" -H "Authorization: Bearer ${SENDER_TOKEN}")"
```

- [ ] **Step 12: Restart + chạy smoke**

Run: `cd backend && ./scripts/stop.sh && ./scripts/dev.sh && ./scripts/smoke-test.sh`
Expected: tất cả PASS, gồm 8 assertion mới; số `pass` tăng từ 26 lên 34.

- [ ] **Step 13: Commit**

```bash
git add backend/services/wallet-core/src backend/services/api-gateway/src backend/scripts/smoke-test.sh
git commit -m "feat(wallet): transaction history read model backed by the ledger"
```

---

### Task 3: Chi tiết giao dịch, chỉ chủ sở hữu

**Files:**
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/service/TransactionQueryService.java`
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/web/TransactionController.java`
- Modify: `backend/scripts/smoke-test.sh`

**Interfaces:**
- Consumes: `TransactionMapper.toItem`, `TransactionDtos.TransactionItem` (Task 2).
- Produces: `TransactionItem get(UUID userId, long entryId)`; `GET /api/v1/transactions/{id}`.

- [ ] **Step 1: Thêm assertion smoke (fail)**

Sau block vừa thêm ở Task 2:

```bash
DEPOSIT_ID="$(printf '%s' "$TX_ALL" | jq -r '[.items[] | select(.type=="DEPOSIT")][0].id')"
check "deposit detail" 200 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/api/v1/transactions/${DEPOSIT_ID}" -H "Authorization: Bearer ${SENDER_TOKEN}")"
check "other user cannot read the entry" 404 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/api/v1/transactions/${DEPOSIT_ID}" -H "Authorization: Bearer ${RECIPIENT_TOKEN}")"
check "unknown entry" 404 "$(curl -s -o /dev/null -w '%{http_code}' \
  "${GATEWAY}/api/v1/transactions/99999999" -H "Authorization: Bearer ${SENDER_TOKEN}")"
```

- [ ] **Step 2: Chạy smoke, thấy fail**

Run: `cd backend && ./scripts/smoke-test.sh`
Expected: FAIL ở `deposit detail` (404 vì chưa có endpoint).

- [ ] **Step 3: Thêm `get` vào service + mapping trong controller**

`get` chạy lại câu select của Task 2 với điều kiện `l.id = ? and w.user_id = ?`; không có dòng → `ApiException.notFound("transaction_not_found", "Transaction not found")`. Controller thêm:

```java
@GetMapping("/{id}")
public TransactionItem get(@RequestAttribute(GatewayGuardFilter.ATTR_USER_ID) UUID userId,
                           @PathVariable long id) {
    return service.get(userId, id);
}
```

- [ ] **Step 4: Restart + chạy smoke, thấy pass**

Run: `cd backend && ./scripts/stop.sh && ./scripts/dev.sh && ./scripts/smoke-test.sh`
Expected: tất cả PASS (37 assertion).

- [ ] **Step 5: Commit**

```bash
git add backend/services/wallet-core/src backend/scripts/smoke-test.sh
git commit -m "feat(wallet): owner-scoped transaction detail endpoint"
```

---

### Task 4: Dashboard spending tính từ sổ cái

**Files:**
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/service/SpendingService.java` (câu `sql` trong `spending`)
- Modify: `backend/scripts/smoke-test.sh`

**Interfaces:**
- Consumes: `ledger_entries`, `wallets`, `WalletProperties.currency()`.
- Produces: không đổi chữ ký `SpendingResponse spending(UUID userId, String range)`; chỉ đổi nguồn dữ liệu.

- [ ] **Step 1: Thêm assertion smoke (fail)**

Sau các assertion của Task 3:

```bash
SPENDING_INCOME="$(curl -s "${GATEWAY}/api/v1/dashboard/spending?range=7d" \
  -H "Authorization: Bearer ${SENDER_TOKEN}" | jq '[.points[].income] | add')"
check "spending counts the deposit as income" "true" \
  "$(jq -n --argjson v "${SPENDING_INCOME}" '$v >= 100000000')"
```

- [ ] **Step 2: Chạy smoke, thấy fail**

Run: `cd backend && ./scripts/smoke-test.sh`
Expected: FAIL — income hiện chỉ có 0 hoặc giá trị < 100,000,000 vì đọc từ `transfers`.

- [ ] **Step 3: Đổi câu SQL**

```sql
select date_trunc(cast(? as text), l.created_at at time zone cast(? as text)) as bucket,
       coalesce(sum(case when l.direction = 'CREDIT' then l.amount else 0 end), 0) as income,
       coalesce(sum(case when l.direction = 'DEBIT' then l.amount else 0 end), 0) as expense
from ledger_entries l
join wallets w on w.id = l.wallet_id
where w.user_id = ?
  and l.created_at >= ?
group by 1
order by 1
```

Truyền tham số theo đúng thứ tự mới (`bucket`, zone, `userId`, `from`). Phần điền mốc 0 và `Range` giữ nguyên.

- [ ] **Step 4: Restart + chạy smoke, thấy pass**

Run: `cd backend && ./scripts/stop.sh && ./scripts/dev.sh && ./scripts/smoke-test.sh`
Expected: tất cả PASS (38 assertion).

- [ ] **Step 5: Commit**

```bash
git add backend/services/wallet-core/src backend/scripts/smoke-test.sh
git commit -m "feat(wallet): derive spending chart from ledger entries"
```

---

### Task 5: `transactionId` trong response chuyển tiền

**Files:**
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/service/TransferExecutor.java`
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/service/TransferService.java`
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/repository/LedgerEntryRepository.java`
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/web/dto/TransferDtos.java`
- Modify: `backend/services/wallet-core/src/main/java/com/novabank/wallet/service/WalletService.java` (chỉ câu mặc định của `internalCredit`)
- Modify: `backend/services/wallet-core/src/test/java/com/novabank/wallet/service/TransferServiceTest.java`
- Modify: `backend/scripts/smoke-test.sh`

**Interfaces:**
- Consumes: `ledgerEntries.saveAll(...)` trả entity đã có id (IDENTITY).
- Produces: `record Result(Transfer transfer, long transactionId)` trong `TransferExecutor`; `execute(Command)` trả `Result`; `TransferResponse` thêm `Long transactionId`; `LedgerEntryRepository.findByTransferIdAndWalletId(UUID, UUID) → Optional<LedgerEntry>`.

- [ ] **Step 1: Sửa test hiện có cho fail**

Trong `TransferServiceTest`: thêm `@Mock LedgerEntryRepository ledgerEntries;` (constructor của service đổi), đổi `when(executor.execute(any())).thenReturn(transfer)` thành `when(executor.execute(any())).thenReturn(new TransferExecutor.Result(transfer, 77L))`, và trong test replay thêm
`when(ledgerEntries.findByTransferIdAndWalletId(transfer.getId(), transfer.getSenderWalletId())).thenReturn(Optional.empty());` để không NPE. Thêm assertion vào test transfer thành công:

```java
assertThat(outcome.response().transactionId()).isEqualTo(77L);
```

Run: `cd backend && ./mvnw -q -pl services/wallet-core test -Dtest=TransferServiceTest`
Expected: FAIL — `cannot find symbol: class Result` / `transactionId()`.

- [ ] **Step 2: Đổi `TransferExecutor.execute` trả `Result`**

Giữ nguyên toàn bộ thân hàm; cuối hàm trả `new Result(transfer, debitEntry.getId())`, với `debitEntry` là phần tử DEBIT của `ledgerEntries.saveAll(List.of(...))` (lấy `saved.get(0)`). Thêm record lồng:

```java
public record Result(Transfer transfer, long transactionId) {}
```

- [ ] **Step 3: Điền `transactionId` trong `TransferService`**

- `TransferDtos.TransferResponse` thêm tham số cuối `Long transactionId`.
- `initiate`: dùng `Result` từ executor → `toResponse(result.transfer(), userId, result.transactionId())`.
- `replayCompleted`: `ledgerEntries.findByTransferIdAndWalletId(transferId, transfer.getSenderWalletId()).map(LedgerEntry::getId).orElse(null)`.
- `get`: chọn wallet theo viewer (`viewerId.equals(senderUserId) ? senderWalletId : recipientWalletId`) rồi tra cùng cách.
- `recent`: truyền `null`.
- Inject `LedgerEntryRepository` vào constructor; thêm method repository:

```java
Optional<LedgerEntry> findByTransferIdAndWalletId(UUID transferId, UUID walletId);
```

- `WalletService.internalCredit`: đổi câu mặc định `"Internal credit"` → `"Nạp tiền vào tài khoản"`.

- [ ] **Step 4: Chạy test, thấy pass**

Run: `cd backend && ./mvnw -q -pl services/wallet-core test -Dtest=TransferServiceTest`
Expected: PASS.

- [ ] **Step 5: Thêm assertion smoke cho biên lai**

Ngay sau block "Transaction history reads the ledger" của Task 2:

```bash
check "receipt has transaction id" "true" "$(json '.transactionId != null')"
```

- [ ] **Step 6: Restart + chạy smoke, thấy pass**

Run: `cd backend && ./scripts/stop.sh && ./scripts/dev.sh && ./scripts/smoke-test.sh`
Expected: tất cả PASS (39 assertion).

- [ ] **Step 7: Commit**

```bash
git add backend/services/wallet-core/src backend/scripts/smoke-test.sh
git commit -m "feat(wallet): return ledger entry id with each transfer"
```

---

### Task 6: API client + trang Giao dịch

**Files:**
- Modify: `lib/api.ts`
- Modify: `app/(app)/transactions/page.tsx`

**Interfaces:**
- Consumes: `GET /api/v1/transactions` (Task 2).
- Produces: `TransactionItem`, `TransactionCounterparty`, `TransactionListResponse`, `TransactionQuery`, `api.transactions(query?)`, `api.transactionById(id)`; `Transfer` thêm `transactionId: string | null`.

- [ ] **Step 1: Thêm type + method vào `lib/api.ts`**

```ts
export interface TransactionCounterparty {
  userId: string | null
  name: string
  phone: string
}

export interface TransactionItem {
  id: string
  transferId: string | null
  reference: string
  type: 'TRANSFER' | 'DEPOSIT'
  direction: 'INCOMING' | 'OUTGOING'
  counterparty: TransactionCounterparty
  amount: number
  currency: string
  balanceAfter: number
  status: string
  flagged: boolean
  note: string | null
  description: string
  createdAt: string
  completedAt: string
}

export interface TransactionListResponse {
  items: TransactionItem[]
  count: number
  nextCursor: string | null
  totals: { incoming: number; outgoing: number; count: number }
  openingBalance: number
  closingBalance: number
}

export interface TransactionQuery {
  limit?: number
  cursor?: string
  direction?: 'INCOMING' | 'OUTGOING'
  from?: string
  to?: string
  walletId?: string
}
```

`api` thêm:

```ts
transactions: (query: TransactionQuery = {}) =>
  apiFetch<TransactionListResponse>(`/api/v1/transactions${toQueryString(query)}`),
transactionById: (id: string) => apiFetch<TransactionItem>(`/api/v1/transactions/${id}`),
```

`toQueryString(query: TransactionQuery): string` là hàm module-private (không export) đặt cạnh `api`, bỏ qua giá trị `undefined`/rỗng, dùng `URLSearchParams`, trả `''` khi không có tham số hoặc `?a=b` khi có. `Transfer` thêm `transactionId: string | null`.

- [ ] **Step 2: Build, thấy pass (chưa dùng type mới)**

Run: `npm run build`
Expected: build thành công.

- [ ] **Step 3: Sửa `app/(app)/transactions/page.tsx`**

- `type Status` bỏ hoàn toàn; xoá state `status`, các nút lọc trạng thái và nhánh `if (status !== 'all' ...)`.
- State: `items`, `nextCursor`, `loadingMore`; `load(reset: boolean)` gọi `api.transactions({ limit: 50, cursor: reset ? undefined : nextCursor ?? undefined })`, reset thì `setItems(response.items)`, ngược lại append.
- Nút **Tải thêm** (`btn btn--quiet`, chỉ hiện khi `nextCursor`) gọi `load(false)`.
- Cột "Nội dung": `{transfer.description || transfer.note || '—'}`.
- Chip loại giao dịch: `type === 'DEPOSIT' ? <span className="chip chip--neutral">Nạp tiền</span> : null`.
- Dòng tổng: `Vào {formatNumber(incoming)} ₫. Ra {formatNumber(outgoing)} ₫.` + nhãn `trong {items.length} giao dịch đã tải`.
- CSV: cột "Nội dung" dùng `description`, thêm cột "Số dư sau".
- Page description: "Toàn bộ tiền vào, tiền ra và tiền nạp."
- `Link` chi tiết giữ `${transfer.id}` (đã là id bút toán).

- [ ] **Step 4: Build + kiểm tra mắt**

Run: `npm run build`
Expected: PASS. Chạy `npm run dev`, đăng nhập 0901000001, mở `/transactions`: thấy dòng "Nạp tiền" (nếu DB dev có credit), không còn tab "Thất bại", bấm "Tải thêm" nếu có `nextCursor`.

- [ ] **Step 5: Commit**

```bash
git add lib/api.ts "app/(app)/transactions/page.tsx"
git commit -m "feat(ui): transactions page reads the ledger-backed API"
```

---

### Task 7: Trang Sao kê đối chiếu với số dư

**Files:**
- Modify: `app/(app)/statements/page.tsx`

**Interfaces:**
- Consumes: `api.transactions({ from, limit })`, `TransactionListResponse.totals/openingBalance/closingBalance` (Task 6).
- Produces: không (trang cuối).

- [ ] **Step 1: Sửa cách tải dữ liệu**

- `load` gọi `api.transactions({ limit: 100, from: period === 'all' ? undefined : isoDaysAgo(Number(period)) })` với `isoDaysAgo` trả `new Date(Date.now() - days*86400000).toISOString()`.
- Lưu `items`, `totals`, `openingBalance`, `closingBalance` vào state; bỏ `useMemo` filter theo kỳ và bỏ các phép `reduce` phía client.
- `incoming = totals.incoming`, `outgoing = totals.outgoing`.

- [ ] **Step 2: Sửa hiển thị**

- Ba ô stat: "Tổng tiền vào" = `incoming`, "Tổng tiền ra" = `outgoing`, "Số dư cuối kỳ" = `closingBalance` (thay "Chênh lệch").
- Bảng: cột "Nội dung" dùng `description || note || '—'`; thêm cột "Số dư sau" (`formatVnd(item.balanceAfter)`).
- Foot của sheet: `Số dư đầu kỳ {formatVnd(openingBalance)} + phát sinh ròng {formatVnd(incoming - outgoing)} = {formatVnd(closingBalance)}. Tổng tính trên toàn kỳ; bảng hiển thị tối đa 100 giao dịch gần nhất.`
- CSV: thêm cột "Số dư sau"; dùng `description`; footer CSV thêm dòng "Số dư đầu kỳ"/"Số dư cuối kỳ".

- [ ] **Step 3: Build + kiểm tra số**

Run: `npm run build`
Expected: PASS. Mở `/statements` chọn 30 ngày và "Tất cả": số dư cuối kỳ phải bằng số dư ở `/accounts` (sai lệch → dừng, báo lại).

- [ ] **Step 4: Commit**

```bash
git add "app/(app)/statements/page.tsx"
git commit -m "feat(ui): statement reconciles opening and closing balance"
```

---

### Task 8: Trang chi tiết giao dịch + link biên lai

**Files:**
- Modify: `app/(app)/transactions/[id]/page.tsx`
- Modify: `app/(app)/transfers/page.tsx` (chỉ block biên lai)

**Interfaces:**
- Consumes: `api.transactionById`, `Transfer.transactionId` (Task 5, 6).
- Produces: không.

- [ ] **Step 1: Sửa trang chi tiết**

- `api.transferById` → `api.transactionById`; state type `TransactionItem`.
- Chip đầu: `type === 'DEPOSIT' ? 'Nạp tiền' : direction === 'INCOMING' ? 'Tiền vào' : 'Tiền ra'`.
- Dòng "Số điện thoại": `{transaction.counterparty.phone || '—'}`.
- Thêm dòng "Số dư sau giao dịch": `{formatVnd(transaction.balanceAfter)}`.
- Dòng "Nội dung": `{transaction.description || transaction.note || '—'}`.
- Câu đối tác: `type === 'DEPOSIT' ? 'Nhận từ' : direction === 'INCOMING' ? 'Nhận từ' : 'Chuyển đến'`.

- [ ] **Step 2: Sửa link biên lai**

Trong `app/(app)/transfers/page.tsx`, thay `href={\`/transactions/${receipt.id}\`}` bằng
`href={receipt.transactionId ? \`/transactions/${receipt.transactionId}\` : '/transactions'}`.

- [ ] **Step 3: Build + kiểm tra**

Run: `npm run build`
Expected: PASS. Chuyển 500.000đ, bấm "Xem chi tiết" ở biên lai → mở đúng giao dịch, có "Số dư sau giao dịch".

- [ ] **Step 4: Commit**

```bash
git add "app/(app)/transactions/[id]/page.tsx" "app/(app)/transfers/page.tsx"
git commit -m "feat(ui): transaction detail shows balance after and deposit type"
```

---

### Task 9: Nối các trang còn lại sang API mới

**Files:**
- Modify: `app/(app)/dashboard/page.tsx`
- Modify: `app/(app)/notifications/page.tsx`
- Modify: `app/(app)/beneficiaries/page.tsx`
- Modify: `app/(app)/transfers/page.tsx` (danh sách gần đây)

**Interfaces:**
- Consumes: `api.transactions`, `TransactionItem` (Task 6).
- Produces: không.

- [ ] **Step 1: Dashboard**

`api.transfers(6)` → `api.transactions({ limit: 6 })`; `toTransaction` nhận `TransactionItem` và dùng `transaction.description` cho `description`, `transaction.counterparty.name` cho `counterparty`, giữ `type: incoming ? 'income' : 'expense'`, `status: 'success'`.

- [ ] **Step 2: Notifications**

`api.transfers(20)` → `api.transactions({ limit: 20 })`; `title` dùng `transfer.description` (đã là câu hoàn chỉnh), giữ `amount`/`incoming`/`href` với `transfer.id`.

- [ ] **Step 3: Beneficiaries**

`api.transfers(100)` → `api.transactions({ limit: 100 })`; chỉ lấy `direction === 'OUTGOING' && type === 'TRANSFER'`; key giữ `counterparty.phone || counterparty.userId`.

- [ ] **Step 4: Transfers page (danh sách gần đây)**

`api.transfers(20)` → `api.transactions({ limit: 20 })`; type state `TransactionItem[]`; map người thụ hưởng gợi ý giữ điều kiện `direction === 'OUTGOING'`. Block biên lai vẫn dùng `Transfer` (response POST).

- [ ] **Step 5: Build**

Run: `npm run build`
Expected: PASS, không còn lỗi type nào nhắc `Transfer` ở 4 file trên.

- [ ] **Step 6: Commit**

```bash
git add "app/(app)/dashboard/page.tsx" "app/(app)/notifications/page.tsx" \
  "app/(app)/beneficiaries/page.tsx" "app/(app)/transfers/page.tsx"
git commit -m "feat(ui): remaining screens read the ledger-backed history"
```

---

### Task 10: Tài liệu + xác minh toàn bộ

**Files:**
- Modify: `docs/system-architecture.md` (§7 data model note, §8 API surface)
- Modify: `backend/README.md` (số assertion smoke)

**Interfaces:**
- Consumes: tất cả task trước.
- Produces: không.

- [ ] **Step 1: Cập nhật `docs/system-architecture.md`**

- §7: thêm một dòng dưới khối `ledger_entries` ghi rằng **lịch sử giao dịch phía khách đọc từ `ledger_entries`**, `type=DEPOSIT` khi `transfer_id IS NULL`.
- §8: thêm hai dòng `GET /api/v1/transactions?limit&cursor&direction&from&to&walletId` (Bearer) và `GET /api/v1/transactions/{id}` (Bearer, owner-only).
- Ghi chú `transactionId` trong response `POST /api/v1/transfers`.

- [ ] **Step 2: Cập nhật `backend/README.md`**

Đổi câu "26 assertions" thành số thực tế sau khi chạy smoke, và thêm một dòng mô tả endpoint lịch sử.

- [ ] **Step 3: Chạy toàn bộ kiểm tra**

```bash
cd backend && ./mvnw test
cd /Users/mac/dungmai1/nova-bank && npm run build
cd backend && ./scripts/stop.sh && ./scripts/dev.sh && ./scripts/smoke-test.sh
```

Expected: `./mvnw test` BUILD SUCCESS cho cả 4 module; `npm run build` thành công; smoke `fail=0`.

- [ ] **Step 4: Chạy kịch bản demo 8 bước (thủ công)**

Đăng nhập `0901000001` / `Nova@123456` → dashboard → nạp 5.000.000đ qua
`POST /internal/v1/wallets/{userId}/credit` → danh sách giao dịch thấy "Nạp tiền vào tài khoản" →
chuyển 500.000đ cho `0901000002` → biên lai → "Xem chi tiết" có "Số dư sau giao dịch" → Sao kê 30
ngày có số dư đầu kỳ/cuối kỳ khớp `/accounts` → đăng nhập `0901000002` thấy tiền vào.

Ghi lại kết quả từng bước vào PR/ghi chú; bước nào lệch số dư là **dừng**, không tự sửa dữ liệu.

- [ ] **Step 5: Commit**

```bash
git add docs/system-architecture.md backend/README.md
git commit -m "docs: record ledger-backed transaction history and new endpoints"
```

---

## Self-review đã chạy

- **Spec coverage:** mỗi mục §5.1–§5.6 của spec có task tương ứng (5.1→Task 2, 5.2→Task 2/3, 5.3→Task 4, 5.4→Task 2, 5.5→Task 6–9, 5.6→Task 1). §6 các quyết định đã nằm trong Global Constraints.
- **Không có bước "TBD"**, không có function nào không được task khác định nghĩa.
- **Type consistency:** `TransactionFilter.parse` cùng chữ ký ở test và service; `TransactionMapper.Row` được dùng đúng ở test; `TransactionItem` field khớp DTO frontend; `transactionId` là `Long` ở Java, `string | null` ở TS và smoke kiểm tra `!= null`.
- **Review Focus:** 5 dòng đều có test (mapper test ×2, smoke reconcile, smoke cross-user, smoke page-2 + build).
