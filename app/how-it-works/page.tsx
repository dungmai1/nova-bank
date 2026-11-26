import type { Metadata } from 'next'
import Link from 'next/link'
import {
  ArrowRight,
  Boxes,
  CheckCircle2,
  Database,
  FileCode2,
  GitBranch,
  KeyRound,
  Layers,
  LockKeyhole,
  ServerCog,
  ShieldCheck,
  Waypoints,
  Workflow,
  Zap,
} from 'lucide-react'
import styles from './how-it-works.module.css'

export const metadata: Metadata = {
  title: 'Cách hệ thống chạy · NOVA BANK',
  description:
    'Kiến trúc, luồng chuyển tiền, idempotency, sổ cái và bằng chứng kiểm thử của NOVA BANK.',
}

const REPO = 'https://github.com/dungmai1/nova-bank/blob/main'

const stack = ['Next.js 16', 'React 19', 'Spring Boot 4.2', 'Java 21', 'PostgreSQL 16', 'Kafka 3.9']

const services = [
  {
    name: 'Identity',
    port: '8081',
    lines: ['đăng nhập, user, phiên', 'RS256 · JWKS · BCrypt 12'],
  },
  {
    name: 'Wallet Core',
    port: '8082',
    lines: ['ví, chuyển tiền, sổ cái', 'khóa ví theo thứ tự id'],
  },
  {
    name: 'Fraud',
    port: '8083',
    lines: ['rule engine không trạng thái', 'PASS · FLAG · BLOCK'],
  },
  {
    name: 'Notification',
    port: '8084',
    lines: ['consumer Kafka', 'dedupe + trạng thái đã đọc'],
  },
]

const branches = [
  ['Fraud PASS', '201', 'Có', 'COMPLETED'],
  ['Fraud FLAG', '201', 'Có, flagged', 'COMPLETED'],
  ['Fraud BLOCK', '403', 'Không', 'Không ghi'],
  ['Fraud không sẵn sàng', '503', 'Không', 'Fail-closed'],
  ['Thiếu số dư', '422', 'Không', 'Không ghi'],
  ['Cùng key, cùng payload', '200', 'Không', 'Replay'],
  ['Cùng key, khác payload', '409', 'Không', 'Từ chối'],
]

const decisions = [
  {
    tag: '01 · Outbox',
    title: 'Không ghi kép database và Kafka',
    why: 'Sự kiện được ghi vào `outbox_events` trong cùng transaction với bút toán. Một worker đọc outbox và publish; consumer dedupe theo `event_id`.',
    trade: 'Event đến muộn hơn một nhịp (eventual consistency), đổi lại không có 2PC và không mất event khi crash.',
    icon: Waypoints,
  },
  {
    tag: '02 · Idempotency',
    title: 'Giữ key trước khi gọi service khác',
    why: 'Key được reserve bằng `INSERT … ON CONFLICT DO NOTHING` trước mọi lời gọi Identity/Fraud. Request hash lưu cùng key để phân biệt retry với payload khác.',
    trade: 'Cần bảng phụ và chính sách dọn key; đổi lại retry của client không thể trừ tiền hai lần.',
    icon: KeyRound,
  },
  {
    tag: '03 · Ledger',
    title: 'Lịch sử đọc từ sổ cái, không từ bảng transfers',
    why: 'Mỗi bút toán là một dòng `ledger_entries` có `balance_after`. Sao kê đối soát được: mở kỳ + vào − ra = cuối kỳ.',
    trade: 'Thêm một mô hình đọc và mapper; đổi lại số dư và lịch sử luôn khớp nhau.',
    icon: Layers,
  },
  {
    tag: '04 · Fraud',
    title: 'Fail-closed khi dịch vụ gian lận không trả lời',
    why: 'Mặc định `fraud-fail-open=false`: không có quyết định thì không chuyển tiền. Rule engine trả lý do để UI giải thích được.',
    trade: 'Availability của fraud ảnh hưởng trực tiếp đến chuyển tiền; bật fail-open là quyết định có ý thức.',
    icon: ShieldCheck,
  },
  {
    tag: '05 · Edge',
    title: 'JWT được xác thực một lần ở gateway',
    why: 'Identity ký RS256, công bố JWKS. Gateway kiểm tra chữ ký, issuer, hạn; xoá header do client tự gửi rồi mới inject `X-User-Id`.',
    trade: 'Key management và xoay khoá là việc thật; service nội bộ phải tin gateway token.',
    icon: LockKeyhole,
  },
  {
    tag: '06 · Scope',
    title: 'Route tĩnh thay vì service discovery',
    why: 'Một compose file, năm tiến trình, route khai báo trong gateway. Đủ để chạy và review locally.',
    trade: 'Không tự co giãn hay failover; khi lớn phải thêm DNS/Kubernetes hoặc registry.',
    icon: GitBranch,
  },
] as const

const flow = [
  {
    actor: 'Client',
    title: 'Gửi yêu cầu kèm Idempotency-Key',
    detail: 'Gateway xác thực JWT, chặn header giả, giới hạn tần suất đăng nhập.',
  },
  {
    actor: 'Wallet',
    title: 'Reserve key trước khi gọi ra ngoài',
    detail: 'Cùng key + cùng payload là replay; cùng key + payload khác là 409.',
  },
  {
    actor: 'Identity',
    title: 'Tìm người nhận theo số điện thoại',
    detail: 'Trả user id, trạng thái và tier qua internal token, không lộ API nội bộ ra edge.',
  },
  {
    actor: 'Fraud',
    title: 'Chấm điểm và trả lý do',
    detail: 'Blocklist, hạn mức, velocity 10 phút, fan-out 24 giờ; PASS/FLAG/BLOCK.',
  },
  {
    actor: 'Wallet',
    title: 'Mở transaction, khoá hai ví theo thứ tự id',
    detail: 'Đọc số dư trong transaction, không đọc trước rồi ghi sau.',
  },
  {
    actor: 'Wallet',
    title: 'Ghi debit, credit, hai bút toán, transfer, outbox',
    detail: 'Tất cả trong một commit. Không có trạng thái “tiền đã đi nhưng key còn treo”.',
  },
  {
    actor: 'Outbox',
    title: 'Relay publish sau commit',
    detail: '`wallet.transfer-completed.v1`; lỗi được retry, DLT sau ba lần.',
  },
  {
    actor: 'Notification',
    title: 'Dedupe rồi tạo hai thông báo',
    detail: '`processed_events(event_id, consumer_group)` và hai dòng notification trong cùng transaction.',
  },
]

const screens = [
  {
    screen: 'Đăng nhập',
    api: 'POST /auth/login · /auth/refresh',
    service: 'Identity',
    data: 'users, auth_sessions, signing_keys',
    test: 'JwtServiceTest, AuthRateLimitFilterTest',
  },
  {
    screen: 'Tổng quan',
    api: 'GET /wallets · /transactions · /dashboard/spending',
    service: 'Wallet Core',
    data: 'wallets, ledger_entries',
    test: 'TransactionMapperTest',
  },
  {
    screen: 'Chuyển tiền',
    api: 'POST /transfers + Idempotency-Key',
    service: 'Gateway → Wallet → Fraud → Identity',
    data: 'transfers, ledger_entries, idempotency_keys, outbox_events',
    test: 'TransferConcurrencyTest, TransferServiceTest',
  },
  {
    screen: 'Sao kê',
    api: 'GET /transactions?from=…',
    service: 'Wallet Core',
    data: 'ledger_entries',
    test: 'TransactionFilterTest',
  },
  {
    screen: 'Thông báo',
    api: 'GET /notifications · POST /{id}/read',
    service: 'Notification',
    data: 'notifications, processed_events',
    test: 'TransferCompletedListenerTest',
  },
  {
    screen: 'Hồ sơ và bảo mật',
    api: 'GET /users/me',
    service: 'Identity',
    data: 'users, auth_sessions',
    test: 'ArchitectureTest',
  },
]

const evidence = [
  {
    title: 'Không thể rút quá số dư',
    body: 'Hai request đồng thời trên cùng một ví; test mở PostgreSQL 16 bằng Testcontainers và khẳng định chỉ một debit thắng.',
    file: 'backend/services/wallet-core/src/test/java/com/novabank/wallet/service/TransferConcurrencyTest.java',
  },
  {
    title: 'Retry không trừ tiền lần hai',
    body: 'Cùng key và payload trả transfer gốc; không sinh thêm bút toán. Payload khác bị từ chối bằng 409.',
    file: 'backend/services/wallet-core/src/test/java/com/novabank/wallet/service/TransferServiceTest.java',
  },
  {
    title: 'Kafka giao hai lần vẫn một thông báo',
    body: 'Dedupe marker và notification được ghi trong cùng transaction; consumer test kiểm tra redelivery.',
    file: 'backend/services/notification-service/src/test/java/com/novabank/notification/service/TransferCompletedListenerTest.java',
  },
  {
    title: 'Ranh giới service không bị phá',
    body: 'ArchUnit kiểm tra package, phụ thuộc và chiều gọi giữa web, service, domain, repository.',
    file: 'backend/services/wallet-core/src/test/java/com/novabank/wallet/ArchitectureTest.java',
  },
]

const commands = `# backend: unit + ArchUnit + Testcontainers
cd backend && ./mvnw test

# end-to-end qua gateway, gồm notification
./scripts/smoke-test.sh

# frontend: typecheck + production build
cd .. && npx tsc --noEmit && npm run build`

const trace = `POST /api/v1/transfers
Authorization: Bearer <jwt>
Idempotency-Key: 7f2c…

201 COMPLETED
{
  "reference": "NB-8H2K4",
  "amount": 500000,
  "transactionId": 129,
  "status": "COMPLETED"
}

→ 1 transfer
→ 2 ledger entries
→ 1 outbox event
→ 2 notifications`

export default function HowItWorksPage() {
  return (
    <div className={styles.page}>
      <header className={styles.topbar}>
        <Link href="/login" className={styles.brand} aria-label="NOVA BANK, về trang đăng nhập">
          <span className={styles.mark} aria-hidden>
            N
          </span>
          <span className={styles.brandText}>
            <span className={styles.brandName}>NOVA BANK</span>
            <span className={styles.brandSub}>Engineering</span>
          </span>
        </Link>

        <nav className={styles.nav} aria-label="Mục lục">
          <a href="#system">Kiến trúc</a>
          <a href="#transfer">Luồng tiền</a>
          <a href="#decisions">Quyết định</a>
          <a href="#evidence">Bằng chứng</a>
          <Link href="/login" className={styles.navCta}>
            Đăng nhập demo
            <ArrowRight size={15} aria-hidden />
          </Link>
        </nav>
      </header>

      <main>
        <section className={styles.hero}>
          <div className={styles.heroCopy}>
            <p className={styles.eyebrow}>
              <Workflow size={14} aria-hidden />
              Case study kỹ thuật
            </p>
            <h1>Tiền đi qua đâu, và vì sao không thể trừ hai lần.</h1>
            <p className={styles.lede}>
              NOVA BANK là một internet banking demo, nhưng phần khó không nằm ở giao diện: chuyển
              tiền có idempotency, sổ cái kép, outbox, kiểm tra gian lận và thông báo đi qua Kafka.
            </p>
            <div className={styles.heroActions}>
              <Link href="/login" className={styles.primary}>
                Đăng nhập demo
                <ArrowRight size={16} aria-hidden />
              </Link>
              <a
                href={`${REPO}/CASE_STUDY.md`}
                className={styles.secondary}
                target="_blank"
                rel="noreferrer"
              >
                Đọc case study
              </a>
            </div>
            <ul className={styles.stack} aria-label="Công nghệ">
              {stack.map((item) => (
                <li key={item}>{item}</li>
              ))}
            </ul>
            <p className={styles.heroNote}>
              4 domain service · 1 gateway · 3 database · 10 test file · CI chạy test và build
            </p>
          </div>

          <aside className={styles.trace} aria-label="Ví dụ request chuyển tiền">
            <div className={styles.traceHead}>
              <span>Transfer, một request</span>
              <span className={styles.traceStatus}>201</span>
            </div>
            <pre>{trace}</pre>
            <p className={styles.traceFoot}>
              Ví dụ minh hoạ, không phải dữ liệu live. Không có số dư hay thông tin khách hàng thật
              trong trang này.
            </p>
          </aside>
        </section>

        <section id="system" className={styles.section}>
          <header className={styles.sectionHead}>
            <p className={styles.kicker}>01 · Kiến trúc</p>
            <h2>Năm service, ba database, một cửa vào.</h2>
            <p>
              Client chỉ nói chuyện với gateway. Gateway xác thực JWT rồi chuyển tiếp kèm identity
              header. Các lời gọi nội bộ dùng token riêng và không route ra edge.
            </p>
          </header>

          <div className={styles.diagram}>
            <div className={styles.diagramRow}>
              <div className={styles.node}>
                <span className={styles.nodeTag}>Client</span>
                <strong>Next.js UI</strong>
                <small>:3002 · App Router · client components</small>
              </div>
            </div>

            <p className={styles.arrow}>↓ HTTPS · Bearer JWT</p>

            <div className={styles.diagramRow}>
              <div className={`${styles.node} ${styles.gateway}`}>
                <span className={styles.nodeTag}>Edge</span>
                <strong>API Gateway</strong>
                <small>:8080 · JWKS · CORS · rate limit · chặn /internal</small>
              </div>
            </div>

            <p className={styles.arrow}>↓ internal token · X-User-Id</p>

            <div className={styles.serviceGrid}>
              {services.map((service) => (
                <div className={styles.node} key={service.name}>
                  <span className={styles.nodeTag}>:{service.port}</span>
                  <strong>{service.name}</strong>
                  {service.lines.map((line) => (
                    <small key={line}>{line}</small>
                  ))}
                </div>
              ))}
            </div>

            <p className={styles.arrow}>↓ dữ liệu và sự kiện</p>

            <div className={styles.storeGrid}>
              <span className={styles.store}>
                <Database size={14} aria-hidden />
                identity_db
              </span>
              <span className={styles.store}>
                <Database size={14} aria-hidden />
                wallet_db
              </span>
              <span className={styles.store}>
                <Database size={14} aria-hidden />
                notification_db
              </span>
              <span className={styles.store}>
                <Boxes size={14} aria-hidden />
                Kafka 3.9
              </span>
            </div>
          </div>

          <p className={styles.caption}>
            Mỗi service sở hữu database riêng; không service nào đọc chéo database của service khác.
            Fraud không có database, chỉ nhận tín hiệu từ Wallet Core.
          </p>
        </section>

        <section id="transfer" className={styles.section}>
          <header className={styles.sectionHead}>
            <p className={styles.kicker}>02 · Luồng tiền</p>
            <h2>Một giao dịch, tám bước có thể kiểm chứng.</h2>
            <p>
              Đường đi của tiền được thiết kế để hai lỗi phổ biến không xảy ra: trừ tiền hai lần khi
              client retry, và trừ quá số dư khi hai request đến cùng lúc.
            </p>
          </header>

          <div className={styles.transferGrid}>
            <ol className={styles.steps}>
              {flow.map((step, index) => (
                <li key={step.title}>
                  <span className={styles.stepNumber} aria-hidden>
                    {String(index + 1).padStart(2, '0')}
                  </span>
                  <div>
                    <span className={styles.actor}>{step.actor}</span>
                    <strong>{step.title}</strong>
                    <p>{step.detail}</p>
                  </div>
                </li>
              ))}
            </ol>

            <aside className={styles.invariants}>
              <h3>Ba bất biến</h3>
              <ul>
                <li>
                  <CheckCircle2 size={16} aria-hidden />
                  Không có hai bút toán debit cho một lần chuyển.
                </li>
                <li>
                  <CheckCircle2 size={16} aria-hidden />
                  Tổng debit và credit của một giao dịch luôn bằng nhau.
                </li>
                <li>
                  <CheckCircle2 size={16} aria-hidden />
                  Một event chỉ tạo một cặp thông báo.
                </li>
              </ul>

              <div className={styles.branchTable}>
                <table>
                  <caption className="visually-hidden">
                    Kết quả xử lý theo quyết định gian lận và trạng thái idempotency
                  </caption>
                  <thead>
                    <tr>
                      <th scope="col">Tình huống</th>
                      <th scope="col">HTTP</th>
                      <th scope="col">Tiền</th>
                    </tr>
                  </thead>
                  <tbody>
                    {branches.map(([label, http, money, note]) => (
                      <tr key={label}>
                        <th scope="row">
                          {label}
                          <small>{note}</small>
                        </th>
                        <td>{http}</td>
                        <td>{money}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </aside>
          </div>

          <p className={styles.caption}>
            Ngưỡng gian lận mặc định: block khi số tiền trên 200 triệu, 5 giao dịch trong 10 phút,
            hoặc 5 người nhận trong 24 giờ; flag từ 50 triệu và một số tín hiệu người nhận mới.
          </p>
        </section>

        <section id="decisions" className={styles.section}>
          <header className={styles.sectionHead}>
            <p className={styles.kicker}>03 · Quyết định</p>
            <h2>Những chỗ đáng review nhất không phải là màu nút.</h2>
            <p>
              Mỗi quyết định dưới đây đều có một cái giá. Mình ghi cả lý do và đánh đổi để người đọc
              có thể phản biện thay vì chỉ nhìn kết quả.
            </p>
          </header>

          <div className={styles.decisionGrid}>
            {decisions.map((decision) => {
              const Icon = decision.icon
              return (
                <article className={styles.decision} key={decision.title}>
                  <div className={styles.decisionHead}>
                    <span className={styles.decisionIcon}>
                      <Icon size={17} aria-hidden />
                    </span>
                    <span className={styles.decisionTag}>{decision.tag}</span>
                  </div>
                  <h3>{decision.title}</h3>
                  <p>{decision.why}</p>
                  <p className={styles.trade}>
                    <strong>Đánh đổi.</strong> {decision.trade}
                  </p>
                </article>
              )
            })}
          </div>
        </section>

        <section id="screens" className={styles.section}>
          <header className={styles.sectionHead}>
            <p className={styles.kicker}>04 · Bản đồ code</p>
            <h2>Mỗi màn hình đi qua service nào, ghi vào bảng nào.</h2>
            <p>
              Bảng này là cầu nối giữa demo và code. Cột cuối là test thật đang giữ hành vi đó, không
              phải mô tả mong muốn.
            </p>
          </header>

          <div className={styles.tableWrap}>
            <table className={styles.screenTable}>
              <thead>
                <tr>
                  <th scope="col">Màn hình</th>
                  <th scope="col">API</th>
                  <th scope="col">Service</th>
                  <th scope="col">Dữ liệu</th>
                  <th scope="col">Test</th>
                </tr>
              </thead>
              <tbody>
                {screens.map((row) => (
                  <tr key={row.screen}>
                    <th scope="row">{row.screen}</th>
                    <td>
                      <code>{row.api}</code>
                    </td>
                    <td>{row.service}</td>
                    <td>
                      <code>{row.data}</code>
                    </td>
                    <td>{row.test}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <p className={styles.caption}>
            Đọc thêm: {' '}
            <a href={`${REPO}/docs/system-architecture.md`} target="_blank" rel="noreferrer">
              system-architecture.md
            </a>{' '}
            · {' '}
            <a href={`${REPO}/docs/feature-diagrams.md`} target="_blank" rel="noreferrer">
              feature-diagrams.md
            </a>
          </p>
        </section>

        <section id="evidence" className={styles.section}>
          <header className={styles.sectionHead}>
            <p className={styles.kicker}>05 · Bằng chứng</p>
            <h2>Test không chỉ để CI xanh.</h2>
            <p>
              Mỗi file dưới đây trả lời một câu hỏi cụ thể về tiền, dữ liệu hoặc ranh giới service.
              Chạy lại được trên máy local bằng Docker.
            </p>
          </header>

          <div className={styles.evidenceGrid}>
            {evidence.map((item) => (
              <article className={styles.evidence} key={item.title}>
                <FileCode2 size={18} aria-hidden />
                <h3>{item.title}</h3>
                <p>{item.body}</p>
                <a href={`${REPO}/${item.file}`} target="_blank" rel="noreferrer">
                  {item.file.split('/').pop()}
                  <ArrowRight size={13} aria-hidden />
                </a>
              </article>
            ))}
          </div>

          <pre className={styles.commands}>{commands}</pre>

          <div className={styles.ciRow}>
            <span>
              <Zap size={15} aria-hidden />
              CI chạy <code>npm run build</code> và <code>./mvnw test</code> trên mỗi push.
            </span>
            <a
              href="https://github.com/dungmai1/nova-bank/actions/workflows/ci.yml"
              target="_blank"
              rel="noreferrer"
            >
              Xem workflow
              <ArrowRight size={14} aria-hidden />
            </a>
          </div>
        </section>

        <section className={styles.close}>
          <div>
            <p className={styles.kicker}>Đọc tiếp</p>
            <h2>Muốn review sâu hơn?</h2>
            <p>
              Case study có bối cảnh, quyết định, lỗi đã xử lý và những gì còn thiếu trước khi thành
              production. Mã nguồn mở trên GitHub.
            </p>
          </div>
          <div className={styles.closeLinks}>
            <a href={`${REPO}/CASE_STUDY.md`} target="_blank" rel="noreferrer">
              CASE_STUDY.md
            </a>
            <a href={`${REPO}/docs/system-architecture.md`} target="_blank" rel="noreferrer">
              system-architecture.md
            </a>
            <a href="https://github.com/dungmai1/nova-bank" target="_blank" rel="noreferrer">
              github.com/dungmai1/nova-bank
            </a>
          </div>
        </section>
      </main>

      <footer className={styles.footer}>
        <span className={styles.footerBrand}>
          <ServerCog size={15} aria-hidden />
          NOVA BANK · engineering walkthrough
        </span>
        <span className={styles.footerNote}>
          Demo, không phải sản phẩm ngân hàng thật. Không có số liệu live trên trang này.
        </span>
      </footer>
    </div>
  )
}
