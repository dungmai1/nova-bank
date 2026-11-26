# Nova Bank — Sơ đồ từng chức năng

Sơ đồ bám theo code hiện tại (`app/`, `lib/api.ts`, `backend/services/`). Mỗi sơ đồ cho biết
màn hình gọi API nào, service nào xử lý và nhánh lỗi ra sao.

> GitHub / VS Code hiển thị Mermaid trực tiếp trong file này.
> Muốn xem dạng trang có menu: mở `docs/feature-diagrams.html` (render bằng Mermaid CDN).

## 0. Bản đồ chức năng

```mermaid
flowchart TD
  App["NOVA BANK — Internet Banking demo"]
  App --> Auth["Xác thực và phiên"]
  App --> Money["Tiền và giao dịch"]
  App --> History["Lịch sử và sao kê"]
  App --> Account["Tài khoản và thiết bị"]

  Auth --> Login["/login"]
  Auth --> Refresh["Refresh token 401"]
  Auth --> Logout["Đăng xuất"]

  Money --> Dash["/dashboard"]
  Money --> Accounts["/accounts"]
  Money --> Transfer["/transfers"]
  Money --> Benef["/beneficiaries"]

  History --> Tx["/transactions"]
  History --> Detail["/transactions/[id]"]
  History --> Statement["/statements"]
  History --> Noti["/notifications"]

  Account --> Profile["/profile"]
  Account --> Security["/security + /login-history"]
  Account --> Settings["/settings"]
  Account --> Cards["/cards"]
```

## 1. Kiến trúc tổng quan

```mermaid
flowchart LR
  UI["Next.js UI :3002"] -->|Bearer JWT| GW["API Gateway :8080"]
  GW --> ID["Identity :8081"]
  GW --> WC["Wallet Core :8082"]
  GW --> NS["Notification :8084"]
  WC -->|internal token| ID
  WC -->|internal token| FR["Fraud :8083"]
  WC --> WDB[("wallet_db")]
  ID --> IDB[("identity_db")]
  NS --> NDB[("notification_db")]
  WC -.->|outbox| K["Kafka :9092"]
  K -.-> NS
```

## 2. Đăng nhập

```mermaid
sequenceDiagram
  autonumber
  participant U as Người dùng
  participant L as Trang /login
  participant API as lib/api.ts
  participant G as API Gateway
  participant I as Identity
  participant S as Storage

  U->>L: nhập số điện thoại/email + mật khẩu
  L->>L: chặn ô rỗng
  L->>API: login(identifier, password, remember)
  API->>G: POST /api/v1/auth/login
  G->>G: rate limit 10 req/phút/IP
  G->>I: chuyển tiếp
  I->>I: BCrypt verify + tạo access/refresh token
  I-->>API: accessToken, refreshToken, user
  API->>S: lưu localStorage hoặc sessionStorage
  API->>S: recordLogin(device, browser, mode)
  API-->>L: AuthResponse
  L-->>U: "Đăng nhập thành công"
  L->>L: 400ms sau chuyển /dashboard
  Note over L,I: 401 → "Sai thông tin đăng nhập"<br/>429 → "Thử lại sau một phút"
```

## 3. Giữ phiên và refresh token

```mermaid
flowchart TD
  A["apiFetch(path)"] --> B["Gắn Bearer access token"]
  B --> C["fetch tới API Gateway"]
  C --> D{"HTTP 401?"}
  D -- Không --> E{"HTTP 2xx?"}
  E -- Có --> F["Trả JSON hoặc undefined"]
  E -- Không --> G["throw ApiError(status, code)"]
  D -- Có --> H["refreshSession — single-flight"]
  H --> I{"Có refresh token?"}
  I -- Không --> J["clearSession()"]
  I -- Có --> K["POST /api/v1/auth/refresh"]
  K --> L{"Thành công?"}
  L -- Không --> J
  L -- Có --> M["saveSession — token xoay vòng"]
  M --> N["Thử lại apiFetch đúng 1 lần"]
  J --> O["Trang gọi redirect /login"]
```

## 4. Đăng xuất

```mermaid
flowchart LR
  A["Nút Đăng xuất trên header"] --> B["logout()"]
  B --> C{"Có refresh token?"}
  C -- Có --> D["POST /api/v1/auth/logout — revoke"]
  C -- Không --> E["Bỏ qua"]
  D --> F["clearSession()"]
  E --> F
  F --> G["Xoá access, refresh, user, remember"]
  G --> H["router.replace('/login')"]
```

## 5. Vỏ ứng dụng và bảo vệ route

```mermaid
flowchart TD
  A["Mở route trong app/(app)/"] --> B["layout mount"]
  B --> C{"Có access token trong storage?"}
  C -- Không --> D["router.replace('/login')"]
  C -- Có --> E["Đọc nova.show_balance"]
  E --> F["ready = true"]
  F --> G["api.me() → GET /api/v1/users/me"]
  G --> H{"Kết quả"}
  H -- 200 --> I["SessionContext.profile"]
  H -- 401 --> J["clearSession → /login"]
  H -- Khác --> K["Banner 'Không tải được hồ sơ' + Thử lại"]
  I --> L["Header + Sidebar + nội dung trang"]
  K --> L
  L --> M["Mọi trang con dùng chung showBalance, profile"]
```

## 6. Tổng quan — Dashboard

```mermaid
flowchart TD
  A["/dashboard"] --> B["SessionContext.profile"]
  A --> C["Promise.all 6 request"]
  C --> C1["GET /api/v1/wallets"]
  C --> C2["GET /api/v1/transactions?limit=6"]
  C --> C3["GET /api/v1/dashboard/spending?range=7d"]
  C --> C4["GET /api/v1/dashboard/spending?range=30d"]
  C --> C5["GET /api/v1/dashboard/spending?range=3m"]
  C --> C6["GET /api/v1/dashboard/spending?range=12m"]
  C1 --> D["Tổng số dư + số tài khoản"]
  C2 --> E["6 giao dịch gần nhất + link chi tiết"]
  C3 --> F["Biểu đồ thu/chi — 4 tab đổi tại chỗ"]
  C4 --> F
  C5 --> F
  C6 --> F
  D --> G["Quick actions + trạng thái bảo mật"]
  E --> G
  F --> G
  C --> X{"Lỗi?"}
  X -- 401 --> Y["clearSession → /login"]
  X -- Khác --> Z["Banner lỗi + Thử lại"]
```

## 7. Tài khoản

```mermaid
flowchart TD
  A["/accounts"] --> B["GET /api/v1/wallets"]
  B --> C["items, totalBalance, accountCount, currency"]
  C --> D["Khối tổng số dư — tôn trọng showBalance"]
  C --> E["Từng ví: PAYMENT / SAVINGS"]
  E --> F["Tên, số dư, trạng thái, id đã che"]
  E --> G["Link chuyển tiền / tải sao kê"]
  B --> H{"Lỗi?"}
  H -- 401 --> I["clearSession → /login"]
  H -- Khác --> J["Banner lỗi + Thử lại"]
```

## 8. Chuyển tiền — phía UI

```mermaid
flowchart TD
  A["/transfers"] --> B["Song song: GET /wallets + GET /transactions?limit=20"]
  B --> C["Chọn ví PAYMENT + gợi ý 4 người đã chuyển gần đây"]
  C --> C0["Ví chọn chỉ để hiển thị — backend luôn dùng ví PAYMENT"]
  C0 --> D["Nhập SĐT, số tiền, nội dung"]
  D --> E{"Validate client"}
  E -- SĐT sai --> E1["Báo 'SĐT chưa hợp lệ'"]
  E -- Số tiền ≤ 0 --> E2["Báo 'Số tiền chưa hợp lệ'"]
  E -- Vượt số dư --> E3["Báo 'Số dư không đủ'"]
  E -- Hợp lệ --> F["POST /api/v1/transfers + Idempotency-Key"]
  F --> G{"Kết quả"}
  G -- 201 hoặc 200 replay --> H["Receipt: số tiền, người nhận, mã tham chiếu"]
  H --> I["Reload ví + link /transactions/{id}"]
  G -- 403 fraud_blocked --> J["Hiện lý do trong properties.reasons"]
  G -- 422 --> K["insufficient_funds, recipient_not_found, ..."]
  G -- 409 --> L["idempotency_key_reused, request_in_progress"]
  G -- 503 --> M["fraud_unavailable — thử lại sau"]
  J --> N["Đổi ví/SĐT/số tiền/nội dung → sinh key mới"]
  K --> N
  L --> N
  M --> N
```

## 9. Chuyển tiền — saga backend

```mermaid
sequenceDiagram
  autonumber
  participant C as Client
  participant G as API Gateway
  participant W as Wallet Core
  participant DB as wallet_db
  participant I as Identity
  participant F as Fraud
  participant K as Kafka
  participant N as Notification

  C->>G: POST /api/v1/transfers + Idempotency-Key
  G->>G: verify RS256 JWT qua JWKS
  G->>W: X-User-Id + gateway token
  W->>DB: reserve idempotency key
  W->>DB: đọc ví người gửi
  W->>I: GET /internal/v1/users/by-phone/{phone}
  I-->>W: người nhận, status, tier
  W->>F: POST /internal/v1/evaluations
  F-->>W: PASS / FLAG / BLOCK
  alt BLOCK
    W-->>C: 403 fraud_blocked
  else PASS hoặc FLAG
    opt FLAG
      W->>W: flagged = true, lưu decision
    end
    opt Giao dịch giá trị lớn
      W->>I: kiểm tra lại trạng thái người nhận
    end
    W->>DB: TX — lock 2 ví theo id, debit, credit, 2 ledger rows, transfer, outbox
    DB-->>W: COMMIT
    W-->>C: 201 kèm transactionId
    W-)K: outbox relay → wallet.transfer-completed.v1
    K-)N: transfer-completed
    N->>N: dedupe + tạo 2 thông báo
  else Fraud không sẵn sàng
    W-->>C: 503 fraud_unavailable — fail-closed
  end
```

## 10. Idempotency của chuyển tiền

```mermaid
stateDiagram-v2
  [*] --> RESERVED: insert on conflict do nothing
  RESERVED --> COMPLETED: commit transfer + ledger + outbox
  RESERVED --> FAILED: lỗi nghiệp vụ, lưu response
  FAILED --> RESERVED: retryable và quá 30 giây
  COMPLETED --> [*]
  note right of RESERVED
    Cùng key + cùng payload → replay 200
    Cùng key + payload khác → 409
    Cùng key khi đang chạy → 409
  end note
```

## 11. Người thụ hưởng

```mermaid
flowchart TD
  A["/beneficiaries"] --> B["GET /api/v1/transactions?limit=100"]
  B --> C["Lọc direction=OUTGOING và type=TRANSFER"]
  C --> D["Gom theo phone hoặc userId"]
  D --> E["Đếm số lần + lần gần nhất"]
  E --> F["Sắp xếp theo lần gần nhất"]
  F --> G["Tìm kiếm theo tên/SĐT tại client"]
  G --> H["Chuyển nhanh → /transfers?to=&name="]
  B --> I{"Lỗi?"}
  I -- 401 --> J["clearSession → /login"]
  I -- Khác --> K["Empty hoặc error state"]
  Note["Danh bạ chỉ dẫn xuất từ giao dịch, không lưu riêng"]
  F -.-> Note
```

## 12. Giao dịch

```mermaid
flowchart TD
  A["/transactions"] --> B["GET /api/v1/transactions?limit=50"]
  B --> C["items + nextCursor + totals"]
  C --> D["Mỗi dòng là một bút toán ledger"]
  D --> E["Lọc chiều: tất cả / vào / ra tại client"]
  D --> F["Tìm theo đối tác, nội dung, mã tham chiếu"]
  E --> G["Tổng vào/ra của phần đang hiện"]
  F --> G
  D --> H["Tải thêm với cursor=nextCursor"]
  H --> B
  D --> I["Xuất CSV phần đang hiện"]
  D --> J["Mở /transactions/{id}"]
  B --> K{"Lỗi?"}
  K -- 401 --> L["clearSession → /login"]
  K -- Khác --> M["Error state + Thử lại"]
```

## 13. Chi tiết giao dịch

```mermaid
flowchart TD
  A["/transactions/[id]"] --> B["GET /api/v1/transactions/{id}"]
  B --> C{"Kết quả"}
  C -- 200 của chủ tài khoản --> D["Số tiền, số dư sau, đối tác, trạng thái, nội dung"]
  D --> E["Copy mã tham chiếu"]
  D --> F["Quay lại danh sách"]
  C -- 401 --> G["clearSession → /login"]
  C -- 403 hoặc 404 --> H["'Không tìm thấy giao dịch này'"]
```

## 14. Sao kê

```mermaid
flowchart TD
  A["/statements"] --> B["Chọn kỳ: 30 / 90 / 365 ngày / tất cả"]
  B --> C["GET /api/v1/transactions?limit=100&from=..."]
  C --> D["items + totals + openingBalance + closingBalance"]
  D --> E["Bảng: thời gian, mã, đối tác, số tiền, số dư sau"]
  D --> F["Đối soát: mở đầu + tiền vào − tiền ra = cuối kỳ"]
  D --> G["Tải CSV UTF-8 có BOM"]
  C --> H{"Lỗi?"}
  H -- 401 --> I["clearSession → /login"]
  H -- Khác --> J["Error state"]
  Note["UI lấy tối đa 100 dòng mỗi kỳ"]
  C -.-> Note
```

## 15. Thông báo — pipeline sự kiện

```mermaid
sequenceDiagram
  autonumber
  participant W as Wallet Core
  participant OB as outbox_events
  participant K as Kafka
  participant N as Notification
  participant NDB as notification_db
  participant UI as /notifications

  W->>OB: ghi event trong cùng TX chuyển tiền
  OB-->>K: OutboxRelay publish wallet.transfer-completed.v1
  K->>N: consume transfer-completed
  N->>NDB: insert processed_events — dedupe
  alt Event đã xử lý
    N->>N: bỏ qua
  else Event mới
    N->>NDB: 2 notification cho người gửi và người nhận, cùng TX
  end
  Note over N,K: Lỗi xử lý → retry 3 lần, sau đó đẩy sang -dlt
  UI->>N: GET /api/v1/notifications?limit=50
  N-->>UI: items + unreadCount
```

## 16. Thông báo — trạng thái đọc

```mermaid
flowchart TD
  A["Mở /notifications"] --> B["GET /api/v1/notifications"]
  B --> C["Render theo kind: TRANSACTION / SECURITY"]
  C --> D["Lọc all / giao dịch / bảo mật"]
  C --> E{"Click một thông báo chưa đọc?"}
  E -- Có --> F["Cập nhật UI ngay — optimistic"]
  F --> G["POST /api/v1/notifications/{id}/read"]
  C --> H["Đọc tất cả"]
  H --> I["Optimistic + POST /notifications/read-all"]
  G --> J{"Lỗi?"}
  I --> J
  J -- 401 --> K["clearSession → /login"]
  J -- Khác --> L["Tải lại danh sách từ server"]
```

## 17. Hồ sơ

```mermaid
flowchart LR
  A["/profile"] --> B["SessionContext.profile — từ GET /users/me"]
  B --> C["Tên, số điện thoại, email"]
  B --> D["Chip KYC, trạng thái, hạng tier"]
  B --> E["Link /security, /login-history, /settings"]
  B -.-> F["Lỗi tải → empty state + thử lại"]
```

## 18. Bảo mật và lịch sử đăng nhập

```mermaid
flowchart TD
  A["/security hoặc /login-history"] --> B["SessionContext.profile"]
  A --> C["localStorage nova.login_history"]
  B --> D["KYC, trạng thái tài khoản, hạng"]
  C --> E["Thiết bị, trình duyệt, mode, thời gian"]
  C --> F["isPersistentSession()"]
  F --> G["Phiên hiện tại: ghi nhớ hoặc tạm"]
  D --> H["Đăng xuất → revoke + clear → /login"]
  E --> I["Xoá lịch sử trên thiết bị"]
  D --> J["Hotline đổi mật khẩu / mở khoá"]
  Note["Lịch sử đăng nhập không lưu trên server"]
  C -.-> Note
```

## 19. Cài đặt

```mermaid
flowchart TD
  A["/settings"] --> B["nova.show_balance trong localStorage"]
  B --> C["Bật/tắt hiện số dư toàn app qua SessionContext"]
  A --> D["Ngôn ngữ và tiền tệ — chỉ hiển thị"]
  A --> E["Xoá dữ liệu trên thiết bị"]
  E --> F["clearLoginHistory() + xoá nova.notifications.read"]
  A --> G["Đăng xuất khỏi thiết bị"]
```

## 20. Thẻ

```mermaid
flowchart LR
  A["/cards"] --> B["Không gọi API"]
  B --> C["Empty state: chưa phát hành thẻ"]
  C --> D["Hotline 1900 8888"]
  C --> E["Link /accounts"]
```

## 21. Quy tắc gian lận

```mermaid
flowchart TD
  A["POST /internal/v1/evaluations"] --> B{"User/SĐT trong blocklist?"}
  B -- Có --> X1["BLOCK: blocked_recipient"]
  B -- Không --> C{"Người nhận ACTIVE?"}
  C -- Không --> X2["BLOCK: recipient_not_active"]
  C -- Có --> D{"Số tiền > 200 triệu?"}
  D -- Có --> X3["BLOCK: amount_above_block_limit"]
  D -- Không --> E{"Đã 5 giao dịch trong 10 phút?"}
  E -- Có --> X4["BLOCK: velocity_exceeded"]
  E -- Không --> F{"Đã 5 người nhận trong 24 giờ?"}
  F -- Có --> X5["BLOCK: fan_out_detected"]
  F -- Không --> G["Chấm điểm mềm"]
  G --> G1["high_amount > 50 triệu: +40"]
  G --> G2["new_recipient_high_amount > 20 triệu: +25"]
  G --> G3["new_account_high_amount — tài khoản < 7 ngày, > 10 triệu: +20"]
  G --> G4["unusual_hour 23h–5h > 30 triệu: +15"]
  G1 --> H{"Có lý do nào?"}
  G2 --> H
  G3 --> H
  G4 --> H
  H -- Không --> P["PASS, score 5"]
  H -- Có --> Q["FLAG, score 5 + điểm cộng, tối đa 95"]
```

## 22. Sổ cái và đối soát

```mermaid
flowchart LR
  A["wallet_db.ledger_entries"] --> B["GET /api/v1/transactions"]
  B --> C["Mỗi dòng = một bút toán"]
  C --> D["direction + balance_after"]
  C --> E["transfer_id NULL → DEPOSIT, đối tác NOVA BANK"]
  B --> F["totals: incoming, outgoing"]
  B --> G["openingBalance: tổng trước mốc from"]
  B --> H["closingBalance = opening + vào − ra"]
  F --> I["UI sao kê đối soát"]
  G --> I
  H --> I
  D --> J["UI hiển thị số dư sau từng dòng"]
```

## Ghi chú triển khai

| Chức năng | API chính | Service |
| --- | --- | --- |
| Đăng nhập / refresh / logout | `/api/v1/auth/*` | Identity |
| Hồ sơ | `/api/v1/users/me` | Identity |
| Tài khoản | `/api/v1/wallets` | Wallet Core |
| Chuyển tiền | `POST /api/v1/transfers` | Gateway → Wallet Core → Fraud → Identity |
| Lịch sử giao dịch | `/api/v1/transactions` | Wallet Core |
| Biểu đồ chi tiêu | `/api/v1/dashboard/spending` | Wallet Core |
| Thông báo | `/api/v1/notifications` | Notification |
| Thẻ | — | chưa có backend |
