# Nova Bank — Lịch sử giao dịch đọc từ sổ cái (design)

Ngày: 2026-11-23 · Trạng thái: chờ duyệt · Người duyệt: chủ dự án

## 1. Vì sao

Backend Nova Bank đã chạy được 6 mảng nhưng không đều: **Transfer** chắc tay, còn
**Transaction** thực chất chỉ là "lịch sử transfer" đọc từ bảng `transfers`, và **Ledger**
chỉ ghi chứ không đọc. Người dùng cuối không thấy được tiền nạp vào, không thấy "số dư sau
giao dịch", và tổng tiền vào/ra trên trang Sao kê không khớp với số dư tài khoản — trong khi
sổ cái trên thực tế **khớp 100%** (đã đối soát 10/10 ví: `balance == SUM(ledger_entries)`).

Mục tiêu là một **bản demo chạy trọn vẹn để trình bày**: chỉ có vai khách hàng, không có màn
quản trị. Tiêu chí "xong" không phải đủ chuẩn ngân hàng thật, mà là: **không màn hình nào còn
mock, không thao tác nào trên sân khấu bấm ra 404, và mọi con số hiển thị đều truy vết được về
dữ liệu thật.**

## 2. Hiện trạng liên quan (đã kiểm chứng)

- `GET /api/v1/wallets`, `/transfers`, `/transfers/{id}`, `/dashboard/spending` chạy thật; 4 trang
  dashboard/accounts/transfers/transactions nối đúng API.
- Trên DB dev hiện tại: `transfers` có 32 dòng, `ledger_entries` có 72 bút toán, trong đó 8 bút toán
  `transfer_id IS NULL` (4 "Số dư ban đầu", 3 "Smoke test funding", 1 "Demo top-up") — những dòng
  này **vô hình** với khách. Đây là trạng thái DB dev, **không phải** thuộc tính của DB seed sạch:
  `DemoDataSeeder` tạo 4 ví, 4 bút toán "Số dư ban đầu" và tối đa 34 transfer (bỏ qua nếu thiếu số dư).
  Vì vậy mọi kiểm tra phải dựa trên **bất biến** (tổng vào − tổng ra == tổng số dư), không dựa trên số đếm.
- `SpendingService` tính thu/chi từ `transfers`, nên tiền nạp không được tính là thu nhập.
- Trang Sao kê tự cộng "Tổng vào/Tổng ra" ở client từ tối đa 100 transfer → "Chênh lệch" không
  bằng số dư.
- Trang Giao dịch có bộ lọc trạng thái "Thất bại" nhưng transfer thất bại **không được lưu**, nên
  bộ lọc đó luôn rỗng.
- `GET /api/v1/ledger`, `/transactions`, `/accounts`, `/customers` đều 404 **qua gateway** (không có route);
  gọi thẳng vào wallet-core thì bị `GatewayGuardFilter` chặn với 401.
- Hồ sơ, Bảo mật, Lịch sử đăng nhập, Thẻ đã **trung thực sẵn**: hồ sơ ghi "liên hệ hotline nếu cần
  cập nhật", lịch sử đăng nhập ghi rõ "không lưu trên máy chủ", Thẻ là empty state thật. Không phải
  mock giả — không cần đụng.
- Lỗi phụ: mọi HTTP method không hỗ trợ trả **500 thay vì 405** (do `@ExceptionHandler(Exception.class)`
  nuốt `HttpRequestMethodNotSupportedException`) ở cả identity-service và wallet-core.

## 3. Phạm vi

### Goals

1. **Ledger trở thành nguồn sự thật của lịch sử giao dịch** phía khách hàng: mọi biến động tiền
   (chuyển đi, nhận về, nạp tiền, số dư ban đầu) đều hiện trong danh sách, chi tiết và sao kê.
2. Mỗi giao dịch hiển thị **số dư sau giao dịch** (`balance_after`) — bằng chứng trực tiếp từ sổ cái.
3. Sao kê có **số dư đầu kỳ / cuối kỳ** tính từ sổ cái, để "tổng vào − tổng ra" khớp số dư.
4. Biểu đồ thu/chi trên dashboard tính từ sổ cái, nên tiền nạp được tính là thu nhập.
5. API lịch sử có lọc theo thời gian/chiều/tài khoản và phân trang keyset; UI dùng được "Tải thêm".
6. Sửa lỗi 500→405 để demo không bị "500" khi khán giả bấm linh tinh.

### Non-goals (không làm trong đợt này)

- Sửa hồ sơ, đổi mật khẩu, reset mật khẩu, KYC, OTP/MFA, quản lý phiên/thiết bị.
- Thẻ, người thụ hưởng lưu sẵn (CRUD), chuyển tiền định kỳ, huỷ/đảo giao dịch.
- Màn quản trị, vai ngân hàng, duyệt giao dịch bị gắn cờ.
- Lịch sử giao dịch **thất bại** (transfer bị chặn/bị từ chối vẫn không lưu vết).
- Tìm kiếm phía server (giữ tìm kiếm phía client, có bỏ dấu sẵn).
- Đa tiền tệ, tài khoản tiết kiệm mở mới qua UI, phí giao dịch.
- `GET /api/v1/ledger` công khai thô (sổ cái chỉ lộ qua giao dịch của chính khách).

### Anti-goals (làm xong mà vẫn tính là thất bại)

- Số dư hiển thị và tổng sao kê vẫn lệch nhau.
- Còn một màn hình bấm vào ra 404 hoặc hiện dữ liệu bịa trong lúc demo.
- Phải sửa tay cơ sở dữ liệu trước khi trình bày để số liệu "trông đúng".
- Đường ghi tiền (debit/credit/ledger/outbox) bị thay đổi hành vi.

## 4. Các hướng đã cân nhắc

**A. Vá quanh `transfers`.** Ghi thêm một dòng `transfers` giả cho mỗi lần nạp tiền (sender = ngân
hàng). Rẻ nhất, không đụng gì. Nhưng bảng "transfer" sẽ chứa cả thứ không phải chuyển tiền; mỗi
loại biến động mới (phí, hoàn tiền, lãi) lại thêm một mẹo; và lịch sử vẫn không đọc từ sổ cái nên
không chứng minh được điều đang muốn khoe.

**B. Lịch sử đọc từ `ledger_entries`.** (đã chọn) Sổ cái đã đúng và đã có đủ mọi biến động, kèm
`balance_after` và `description`. Chỉ cần một query join `wallets → ledger_entries → transfers`.
Không bảng mới, không backfill (72 dòng cũ dùng được ngay), không đụng đường ghi. Đổi lại: phải
chuyển vài trang frontend sang API mới và chấp nhận id giao dịch là số thứ tự của bút toán.

**C. Projection qua outbox/Kafka.** Đúng kiểu ngân hàng nhất nhưng eventually consistent: giao dịch
vừa chuyển có thể chưa hiện trong 1–2 giây, presenter phải F5 chờ. Loại vì hại trải nghiệm demo.

Chủ dự án đã chọn **B**.

## 5. Thiết kế

### 5.1 Read model: một query cho lịch sử

Nguồn: `ledger_entries` join `wallets` (lọc theo `user_id`) left join `transfers` (lấy đối tác, mã
tham chiếu, cờ gian lận). Mỗi dòng sổ cái = một dòng lịch sử; `direction` DEBIT→`OUTGOING`,
CREDIT→`INCOMING`. Bút toán không có transfer ⇒ `type = DEPOSIT`, đối tác hiển thị là **NOVA BANK**,
mã tham chiếu sinh dạng `DEP-00001245`.

```sql
select l.id, l.transfer_id, l.direction, l.amount, l.balance_after, l.description, l.created_at,
       t.reference, t.flagged, t.note,
       case when l.direction = 'DEBIT' then t.recipient_user_id  else t.sender_user_id  end as cp_user_id,
       case when l.direction = 'DEBIT' then t.recipient_name     else t.sender_name     end as cp_name,
       case when l.direction = 'DEBIT' then t.recipient_phone    else t.sender_phone    end as cp_phone
from ledger_entries l
join wallets w        on w.id = l.wallet_id
left join transfers t on t.id = l.transfer_id
where w.user_id = :userId
  and (:cursor   is null or l.id < :cursor)
  and (:from     is null or l.created_at >= :from)
  and (:to       is null or l.created_at <  :to)
  and (:direction is null or l.direction = :direction)
  and (:walletId is null or l.wallet_id = :walletId)
order by l.id desc
limit :limit
```

Sắp xếp theo `l.id desc` vì sổ cái là append-only và id tăng theo thứ tự ghi; dữ liệu seed cũng
được ghi theo thứ tự thời gian. Tổng hợp dùng cùng mệnh đề `where` (bỏ `cursor`), chạy thêm một
truy vấn aggregate; số dư đầu kỳ = tổng có dấu của các bút toán **trước** `from`.

### 5.2 API mới (wallet-core, qua gateway)

`GET /api/v1/transactions`

| Tham số | Kiểu | Mặc định | Ghi chú |
|---|---|---|---|
| `limit` | int 1..100 | 20 | vượt khoảng → 400 `invalid_limit` |
| `cursor` | string (số) | — | id bút toán cuối trang trước; sai định dạng → 400 `invalid_cursor` |
| `from`, `to` | ISO-8601 instant | — | `from > to` → 400 `invalid_date_range` |
| `direction` | `INCOMING`\|`OUTGOING` | — | sai → 400 `invalid_direction` |
| `walletId` | UUID | — | chỉ nhận ví thuộc user; ví người khác → 404 `wallet_not_found` |

```json
{
  "items": [{
    "id": "1245",
    "transferId": "8f0c…" ,
    "reference": "TRF2026112315301200042",
    "type": "TRANSFER",
    "direction": "OUTGOING",
    "counterparty": { "userId": "b1e2…", "name": "Trần Hùng", "phone": "0901000002" },
    "amount": 500000.00,
    "currency": "VND",
    "balanceAfter": 39500000.00,
    "status": "COMPLETED",
    "flagged": false,
    "note": "Tiền ăn",
    "description": "Chuyển tiền đến Trần Hùng",
    "createdAt": "2026-11-23T08:30:12Z",
    "completedAt": "2026-11-23T08:30:12Z"
  }],
  "count": 20,
  "nextCursor": "1206",
  "totals": { "incoming": 42000000.00, "outgoing": 1500000.00, "count": 24 },
  "openingBalance": 41500000.00,
  "closingBalance": 82000000.00
}
```

- `count` = số phần tử trang này; `totals` = tổng của **toàn bộ** tập khớp bộ lọc (không chỉ trang).
- `openingBalance`/`closingBalance` chỉ có khi truyền `from` (closure: `opening + incoming − outgoing`).
- `nextCursor` = `null` khi hết trang.
- `id` serialize dạng **chuỗi** để frontend dùng thống nhất với UUID cũ.
- `counterparty.userId` có thể `null` (bút toán nạp tiền). `completedAt` giữ lại bằng `createdAt`
  để không phải sửa 6 trang đang đọc trường này.

`GET /api/v1/transactions/{id}` → một item như trên; chỉ trả bút toán thuộc ví của người gọi, còn lại
404 `transaction_not_found`.

Cả hai endpoint lấy `user_id` từ request attribute do `GatewayGuardFilter` đọc ra; header `X-User-Id`
được **gateway tiêm** ở `api-gateway/.../security/IdentityHeaderFilter` (nơi đồng thời strip header do
client tự gửi). Wallet-core chỉ kiểm tra gateway token và ánh xạ header → attribute, không tự xác thực JWT.

**Giá trị suy ra cho dòng chỉ có sổ cái (nạp tiền, số dư ban đầu):**

| Trường | Giá trị | Lý do |
|---|---|---|
| `status` | luôn `"COMPLETED"` (tổng hợp, không lấy từ `transfers`) | mọi renderer hiện coi khác `COMPLETED` là "Thất bại"; null sẽ thành chip đỏ sai |
| `flagged` | `false` | không có quyết định gian lận cho khoản nạp |
| `reference` | `DEP-<id>` (zero-pad 8) | chưa có mã tham chiếu thật cho bút toán nội bộ |
| `counterparty` | `{ userId: null, name: "NOVA BANK", phone: "" }` | UI in số điện thoại vô điều kiện; chuỗi rỗng + trang chi tiết hiển thị "—" |
| `note` | `null` | giữ nguyên nghĩa "ghi chú khách nhập" |
| `description` | `ledger_entries.description` | đây mới là nhãn thật: "Số dư ban đầu" vs "Nạp tiền vào tài khoản" |

**Ngữ nghĩa tổng hợp:** `from`, `to`, `walletId` áp cho cả dòng, `totals` và số dư đầu/cuối kỳ.
Riêng `direction` **chỉ** áp cho dòng và `totals` — không áp cho `openingBalance`, nếu không số dư đầu kỳ
sẽ thành tổng có dấu của một chiều và `closing = opening + in − out` sai. `openingBalance` và
`closingBalance` **luôn** được trả: không truyền `from` thì `openingBalance = 0` và `closingBalance`
bằng tổng số dư hiện tại của các ví người dùng (đúng bằng tổng sổ cái vì sổ cái đã đối soát khớp).
Nhờ vậy tab "Tất cả" của Sao kê vẫn có số để đối chiếu.

`POST /api/v1/transfers` giữ nguyên response, **thêm trường** `transactionId` (id bút toán DEBIT của
người gửi) để màn "Giao dịch hoàn tất" mở được chi tiết. `GET /api/v1/transfers*` giữ nguyên để
tương thích; lịch sử chuyển sang API mới.

### 5.3 Dashboard

`SpendingService` chuyển sang đọc `ledger_entries` join `wallets`, CREDIT = income, DEBIT = expense,
vẫn chia bucket day/week/month và vẫn điền đủ mốc 0 như hiện tại. Hệ quả hiển thị: tiền nạp và số dư
ban đầu vào đúng ô "thu nhập" — đúng bản chất.

### 5.4 Gateway

Thêm route `wallet-core` cho `Path=/api/v1/transactions/**` (hiện chỉ có `/wallets/**`, `/transfers/**`,
`/dashboard/**`, nên API mới sẽ 404 nếu quên).

### 5.5 Frontend

`lib/api.ts`: thêm `TransactionItem`, `TransactionListResponse`, `api.transactions(params)`,
`api.transactionById(id)`; `Transfer` thêm `transactionId: string | null`. Giữ `api.transfers`,
`api.transferById` để không phá luồng chuyển tiền.

| File | Thay đổi |
|---|---|
| `app/(app)/dashboard/page.tsx` | recent 6 dùng `api.transactions`, map `description` sẵn từ server (bỏ logic ghép chuỗi) |
| `app/(app)/transactions/page.tsx` | dùng API mới; nút **Tải thêm** khi có `nextCursor`; bỏ tab "Thất bại"; chip "Nạp tiền" cho `type=DEPOSIT`; cột "Nội dung" đọc `description` thay `note`; tìm kiếm vẫn phía client; dòng "Vào … Ra …" đổi thành tổng của **các dòng đã tải** với nhãn "trong N giao dịch đã tải" (không dùng `totals` ở đây vì tìm kiếm chạy client) |
| `app/(app)/transactions/[id]/page.tsx` | `api.transactionById`; thêm dòng "Số dư sau giao dịch"; chip "Nạp tiền" cho `type=DEPOSIT`; số điện thoại rỗng hiển thị "—" |
| `app/(app)/statements/page.tsx` | gửi `from` theo kỳ (tab "Tất cả" không gửi); dùng `totals`/`openingBalance`/`closingBalance` của server thay vì tự cộng; cột "Nội dung" đọc `description`; CSV thêm cột số dư sau; sửa footnote "tối đa 100" |
| `app/(app)/notifications/page.tsx` | `api.transactions(20)` |
| `app/(app)/beneficiaries/page.tsx` | `api.transactions(100)` (chỉ lấy `OUTGOING` như cũ) |
| `app/(app)/transfers/page.tsx` | danh sách gần đây dùng `api.transactions(20)`; link biên lai `/transactions/${receipt.transactionId}` |

Không đổi component `recent-transactions` (đã nhận props dạng chung).

### 5.6 Sửa 500 → 405

Thêm handler `HttpRequestMethodNotSupportedException` (405 `method_not_allowed`) vào
`GlobalExceptionHandler` của identity-service và wallet-core, đặt **trước** handler `Exception`.
Chỉ có 405 là cần: đường demo luôn đi qua gateway, nên `NoResourceFoundException` không bao giờ lộ ra
(gateway tự trả 404 cho path không có route). Đây là sửa lỗi vệ sinh, không phải tính năng của demo.

## 6. Quyết định tôi tự chọn (nhờ bạn soi khi đọc)

1. **Id giao dịch = id bút toán sổ cái**, serialize dạng chuỗi. Không thêm bảng, không đổi khoá.
   Đánh đổi: id lộ số thứ tự nội bộ; `/transfers/{uuid}` cũ không còn là link chi tiết.
2. **Không thêm cột `entry_type`**: `type` suy ra từ `transfer_id` null hay không. Nếu sau này có phí
   hoặc lãi, sẽ phải thêm cột — ghi nhận là nợ kỹ thuật.
3. **Nạp tiền hiển thị đối tác là NOVA BANK**, `userId = null`, mã `DEP-<id>`.
4. **Nạp tiền vẫn đi qua API nội bộ** (`POST /internal/v1/wallets/{userId}/credit`), không mở endpoint
   cho khách tự nạp. Trên sân khấu, người trình bày gọi bằng curl/Postman để kể câu chuyện "tiền vào".
5. **Bỏ tab "Thất bại"** thay vì thêm bảng lưu giao dịch thất bại.
6. **Giữ 100 dòng/trang** cho Sao kê và Người thụ hưởng; riêng trang Giao dịch có "Tải thêm".
7. **Không thêm index**: dữ liệu demo vài chục dòng; index `(wallet_id, created_at desc)` đã đủ.
8. **Dòng nạp tiền luôn mang `status = COMPLETED`** (tổng hợp trong read model, không lấy từ
   `transfers`) để mọi chip trạng thái hiện có không đổi thành "Thất bại".
9. **Nhãn giao dịch lấy từ `description`** của sổ cái, không phải `note`. Riêng câu mặc định khi nạp
   tiền (`WalletService.internalCredit`) đổi từ `"Internal credit"` sang `"Nạp tiền vào tài khoản"`
   — chỉ đổi chuỗi hiển thị, không đổi hành vi ghi.

## 7. Kiểm thử và xác minh

- **Unit (wallet-core)**: repo hiện **không** có mẫu mock `JdbcTemplate` (các test sẵn có chỉ mock
  service/repository). Vì vậy tách phần thuần ra để test không cần DB: `TransactionFilter.parse(...)`
  (limit/cursor/direction/from>to → exception đúng mã) và `TransactionMapper.toItem(Row)` (transfer,
  deposit, direction, reference `DEP-…`, counterparty null, status tổng hợp) + `nextCursor`. Phần SQL
  để smoke test lo.
- **Smoke test mở rộng** (`backend/scripts/smoke-test.sh`) — assert **bất biến**, không assert số đếm
  (DB seed sạch khác DB dev): nạp tiền → `GET /transactions` có item `type=DEPOSIT` với `balanceAfter`
  đúng; `closingBalance − openingBalance == totals.incoming − totals.outgoing`; `totals` khớp
  `GET /wallets.totalBalance` khi lấy toàn bộ; chi tiết item đó trả 200; user khác mở item đó nhận 404;
  `?direction=OUTGOING` không lẫn INCOMING và `openingBalance` không đổi khi thêm `direction`;
  `limit=0` trả 400.
- **Kiểm tra thủ công theo kịch bản demo** (8 bước, có bước nạp tiền): đăng nhập 0901000001 → dashboard
  → nạp 5.000.000đ qua API nội bộ (kể: "khách nạp tiền") → thấy dòng "Nạp tiền vào tài khoản" ở đầu
  danh sách → chuyển 500.000đ cho 0901000002 → biên lai → "Xem chi tiết" thấy số dư sau giao dịch →
  Sao kê 30 ngày: tổng vào/ra, số dư đầu kỳ + phát sinh = số dư cuối kỳ = số dư trang Tài khoản →
  đăng nhập 0901000002 thấy tiền vào.
- `./mvnw test` và `npm run build` phải xanh trước khi kết luận.

## 8. Rủi ro

| Rủi ro | Giảm thiểu |
|---|---|
| Đổi `SpendingService` làm biểu đồ đổi số ngay trước demo | Chụp lại số liệu trước/sau trên dữ liệu seed; đây là thay đổi có chủ đích |
| Link cũ `/transactions/<uuid>` chết | Trong demo không có bookmark; biên lai đổi sang `transactionId` |
| Sổ cái có bút toán "Số dư ban đầu" 400 ngày trước, hiện trong kỳ "Tất cả" | Giữ nguyên và đặt tên đúng bản chất; là điểm kể chuyện, không phải lỗi |
| Query mới chậm khi dữ liệu lớn | Ngoài phạm vi demo; ghi nhận index cần thêm nếu dùng thật |
| Sửa handler lỗi ảnh hưởng response cũ | Chỉ đổi 500 → 405/404 cho trường hợp chưa từng có handler |

## 9. Việc còn lại cho builder

- Chọn tên lớp/package cụ thể (`TransactionQueryService`, `TransactionController`, DTO record).
- Cách map `JdbcTemplate` → record (dùng `RowMapper` hay `BeanPropertyRowMapper`).
- Thứ tự commit: backend → smoke → frontend, hay frontend trước với API giả lập.
- Cách tách mapper/filter thành hàm thuần để test (gợi ý: `TransactionMapper` nhận `ResultSet`, hoặc
  một record row trung gian).

## 10. Thứ tự thực hiện (đề xuất)

1. Handler 405/404 (2 file, độc lập, rẻ).
2. Route gateway + `TransactionQueryService` + controller + DTO.
3. Test đơn vị + mở rộng smoke test, chạy trên dữ liệu thật đang có.
4. `SpendingService` chuyển sang sổ cái.
5. `transactionId` trong response chuyển tiền.
6. Frontend: `lib/api.ts` → 7 file trang.
7. Cập nhật `docs/system-architecture.md` (§7, §8) và chạy lại kịch bản demo.
