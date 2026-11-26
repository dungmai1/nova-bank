import Link from 'next/link'
import { ArrowRight, Check } from 'lucide-react'

export interface Transaction {
  id: string
  description: string
  amount: number
  type: 'income' | 'expense'
  status: 'success' | 'pending' | 'failed'
  date: string
  time: string
  counterparty?: string
  note?: string
}

interface RecentTransactionsProps {
  transactions?: Transaction[]
  loading?: boolean
}

const statusLabel: Record<Transaction['status'], string> = {
  success: 'Thành công',
  pending: 'Đang xử lý',
  failed: 'Thất bại',
}

const statusClass: Record<Transaction['status'], string> = {
  success: 'chip chip--ok',
  pending: 'chip chip--warn',
  failed: 'chip chip--error',
}

const formatCurrency = (amount: number) => new Intl.NumberFormat('vi-VN').format(amount)

const formatDate = (dateStr: string) => {
  const date = new Date(`${dateStr}T00:00:00`)
  const today = new Date()
  const yesterday = new Date(today)
  yesterday.setDate(yesterday.getDate() - 1)

  if (date.toDateString() === today.toDateString()) {
    return 'Hôm nay'
  }
  if (date.toDateString() === yesterday.toDateString()) {
    return 'Hôm qua'
  }
  return new Intl.DateTimeFormat('vi-VN').format(date)
}

const transactionName = (transaction: Transaction) =>
  transaction.counterparty ?? transaction.description

const transactionNote = (transaction: Transaction) =>
  transaction.note?.trim() || transaction.description

const initials = (name: string) =>
  name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0] ?? '')
    .join('')
    .toUpperCase()

function groupByDate(rows: Transaction[]) {
  const groups: Array<{ date: string; rows: Transaction[] }> = []
  for (const transaction of rows) {
    const current = groups[groups.length - 1]
    if (current && current.date === transaction.date) {
      current.rows.push(transaction)
    } else {
      groups.push({ date: transaction.date, rows: [transaction] })
    }
  }
  return groups
}

export default function RecentTransactions({
  transactions,
  loading = false,
}: RecentTransactionsProps) {
  const rows = transactions ?? []
  const groups = groupByDate(rows)

  return (
    <section className="sheet recent-card" aria-labelledby="transactions-title">
      <div className="sheet__head">
        <div>
          <h2 id="transactions-title" className="sheet__title">
            Giao dịch gần đây
          </h2>
          <p className="sheet__sub">Cập nhật từ sổ cái của bạn</p>
        </div>
        <Link href="/transactions" className="btn btn--text">
          Xem tất cả
          <ArrowRight size={14} aria-hidden />
        </Link>
      </div>

      <table className="ledger ledger--recent">
        <caption className="visually-hidden">
          Các giao dịch gần đây của bạn, gồm đối tác, nội dung, số tiền và trạng thái.
        </caption>
        <thead>
          <tr>
            <th scope="col">Đối tác</th>
            <th scope="col" className="ledger__note">
              Nội dung
            </th>
            <th scope="col" className="num">
              Số tiền
            </th>
            <th scope="col">Trạng thái</th>
          </tr>
        </thead>

        {loading ? (
          <tbody>
            {[0, 1, 2, 3].map((row) => (
              <tr key={row} aria-hidden>
                <td className="ledger__partner">
                  <span className="skeleton skeleton--pulse skeleton--row" />
                </td>
                <td className="ledger__note">
                  <span className="skeleton skeleton--pulse skeleton--row" />
                </td>
                <td className="num">
                  <span className="skeleton skeleton--pulse skeleton--row skeleton--amount" />
                </td>
                <td>
                  <span className="skeleton skeleton--pulse skeleton--chip" />
                </td>
              </tr>
            ))}
          </tbody>
        ) : groups.length === 0 ? (
          <tbody>
            <tr>
              <td colSpan={4}>
                <div className="empty-row">
                  <p className="empty-row__title">Chưa có giao dịch.</p>
                  <p>Các khoản tiền vào và ra sẽ xuất hiện ở đây.</p>
                </div>
              </td>
            </tr>
          </tbody>
        ) : (
          groups.map((group) => (
            <tbody key={group.date}>
              <tr className="ledger-group">
                <th colSpan={4} scope="colgroup">
                  <span>{formatDate(group.date)}</span>
                  <span className="ledger-group__count">{group.rows.length} giao dịch</span>
                </th>
              </tr>
              {group.rows.map((transaction) => {
                const name = transactionName(transaction)
                return (
                  <tr key={transaction.id}>
                    <td className="ledger__partner">
                      <span className="tx-party">
                        <span className="tx-party__avatar" aria-hidden>
                          {initials(name)}
                        </span>
                        <span className="tx-party__name">{name}</span>
                      </span>
                    </td>
                    <td className="ledger__note">{transactionNote(transaction)}</td>
                    <td
                      className={`num ledger__amount ${
                        transaction.type === 'income' ? 'amount--in' : 'amount--out'
                      }`}
                    >
                      {transaction.type === 'income' ? '+' : '-'}
                      {formatCurrency(transaction.amount)}&nbsp;₫
                    </td>
                    <td className="ledger__status">
                      {transaction.status === 'success' ? (
                        <span className="tx-state tx-state--ok">
                          <Check size={13} aria-hidden />
                          Thành công
                        </span>
                      ) : (
                        <span className={statusClass[transaction.status]}>
                          {statusLabel[transaction.status]}
                        </span>
                      )}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          ))
        )}
      </table>
    </section>
  )
}
