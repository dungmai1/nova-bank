'use client'

import { useEffect, useState } from 'react'

export interface ChartData {
  period: string
  income: number
  expense: number
}

type Period = '7-days' | '30-days' | '3-months' | '12-months'

const defaultDataByPeriod: Record<Period, ChartData[]> = {
  '7-days': [],
  '30-days': [],
  '3-months': [],
  '12-months': [],
}

const periods: Array<{ label: string; value: Period }> = [
  { label: '7 ngày', value: '7-days' },
  { label: '30 ngày', value: '30-days' },
  { label: '3 tháng', value: '3-months' },
  { label: '12 tháng', value: '12-months' },
]

const formatCurrency = (amount: number) =>
  new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 }).format(amount)

const formatCompact = (amount: number) =>
  new Intl.NumberFormat('vi-VN', {
    notation: 'compact',
    compactDisplay: 'short',
    maximumFractionDigits: 1,
  }).format(amount)

function FlowChart({ data, compact }: { data: ChartData[]; compact: boolean }) {
  const WIDTH = compact ? 360 : 720
  const HEIGHT = compact ? 220 : 240
  const PAD = compact
    ? { top: 12, right: 6, bottom: 30, left: 56 }
    : { top: 18, right: 10, bottom: 36, left: 62 }
  const TICKS = compact ? 3 : 4
  const PLOT_WIDTH = WIDTH - PAD.left - PAD.right
  const PLOT_HEIGHT = HEIGHT - PAD.top - PAD.bottom

  const max = Math.max(1, ...data.flatMap((point) => [point.income, point.expense]))
  const slot = PLOT_WIDTH / Math.max(data.length, 1)
  const barWidth = Math.min(16, Math.max(7, slot * 0.2))
  const gap = Math.max(3, barWidth * 0.35)
  const baseline = PAD.top + PLOT_HEIGHT
  const labelEvery = data.length > (compact ? 6 : 8) ? 2 : 1

  return (
    <div className="flow-canvas">
      <svg
        viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
        role="img"
        aria-labelledby="flow-chart-title flow-chart-desc"
      >
        <title id="flow-chart-title">Thu nhập và chi tiêu theo kỳ</title>
        <desc id="flow-chart-desc">
          Biểu đồ cột so sánh tiền vào và tiền ra của từng kỳ trong khoảng thời gian đang chọn.
        </desc>

        {Array.from({ length: TICKS + 1 }, (_, index) => {
          const value = (max / TICKS) * index
          const y = baseline - (PLOT_HEIGHT / TICKS) * index
          return (
            <g key={index}>
              <line
                className="flow-grid"
                x1={PAD.left}
                x2={WIDTH - PAD.right}
                y1={y}
                y2={y}
              />
              <text className="flow-tick" x={PAD.left - 12} y={y + 4} textAnchor="end">
                {index === 0 ? '0' : formatCompact(value)}
              </text>
            </g>
          )
        })}

        {data.map((point, index) => {
          const center = PAD.left + slot * index + slot / 2
          const incomeHeight = (point.income / max) * PLOT_HEIGHT
          const expenseHeight = (point.expense / max) * PLOT_HEIGHT
          return (
            <g key={`${point.period}-${point.income}-${point.expense}`}>
              <title>
                {`${point.period}: thu ${formatCurrency(point.income)} đồng, chi ${formatCurrency(
                  point.expense,
                )} đồng`}
              </title>
              {point.income > 0 && (
                <rect
                  className="flow-rect flow-rect--in"
                  x={center - barWidth - gap / 2}
                  y={baseline - incomeHeight}
                  width={barWidth}
                  height={incomeHeight}
                  rx={4}
                />
              )}
              {point.expense > 0 && (
                <rect
                  className="flow-rect flow-rect--out"
                  x={center + gap / 2}
                  y={baseline - expenseHeight}
                  width={barWidth}
                  height={expenseHeight}
                  rx={4}
                />
              )}
              {index % labelEvery === 0 && (
                <text className="flow-xlabel" x={center} y={HEIGHT - 10} textAnchor="middle">
                  {point.period}
                </text>
              )}
            </g>
          )
        })}

        <line
          className="flow-axis"
          x1={PAD.left}
          x2={WIDTH - PAD.right}
          y1={baseline}
          y2={baseline}
        />
      </svg>
    </div>
  )
}

export default function SpendingChart({
  dataByPeriod = defaultDataByPeriod,
  loading = false,
}: {
  dataByPeriod?: Partial<Record<Period, ChartData[]>>
  loading?: boolean
}) {
  const [period, setPeriod] = useState<Period>('30-days')
  const [compact, setCompact] = useState(false)

  useEffect(() => {
    const query = window.matchMedia('(max-width: 40rem)')
    const sync = () => setCompact(query.matches)
    sync()
    query.addEventListener('change', sync)
    return () => query.removeEventListener('change', sync)
  }, [])
  const data = dataByPeriod[period] ?? defaultDataByPeriod[period]
  const totalIncome = data.reduce((sum, point) => sum + point.income, 0)
  const totalExpense = data.reduce((sum, point) => sum + point.expense, 0)
  const balance = totalIncome - totalExpense
  const empty = data.length === 0 || data.every((point) => point.income === 0 && point.expense === 0)

  return (
    <section className="sheet flow-card" aria-labelledby="flow-title">
      <div className="sheet__head flow-head">
        <div>
          <h2 id="flow-title" className="sheet__title">
            Dòng tiền
          </h2>
          <p className="sheet__sub">Tiền vào và tiền ra theo từng kỳ</p>
        </div>
        <div className="tabs" role="group" aria-label="Khoảng thời gian dòng tiền">
          {periods.map((option) => (
            <button
              key={option.value}
              type="button"
              className="tab"
              aria-pressed={period === option.value}
              onClick={() => setPeriod(option.value)}
            >
              {option.label}
            </button>
          ))}
        </div>
      </div>

      <div className="sheet__body">
        {loading ? (
          <div className="flow-loading" aria-busy="true" aria-label="Đang tải dòng tiền">
            <div className="skeleton skeleton--pulse flow-loading__summary" />
            {[0, 1, 2, 3].map((row) => (
              <div className="skeleton skeleton--pulse skeleton--row" key={row} />
            ))}
          </div>
        ) : empty ? (
          <div className="empty-row empty-row--roomy">
            <p className="empty-row__title">Chưa có dòng tiền trong kỳ này.</p>
            <p>Thu nhập và chi tiêu sẽ xuất hiện sau giao dịch đầu tiên.</p>
          </div>
        ) : (
          <>
            <div className="flow-summary">
              <div className="flow-stat">
                <p className="flow-stat__label">Thu nhập</p>
                <p className="flow-stat__value flow-stat__value--in">
                  {formatCurrency(totalIncome)}&nbsp;₫
                </p>
              </div>
              <div className="flow-stat">
                <p className="flow-stat__label">Chi tiêu</p>
                <p className="flow-stat__value">{formatCurrency(totalExpense)}&nbsp;₫</p>
              </div>
              <div className="flow-stat">
                <p className="flow-stat__label">Tiết kiệm</p>
                <p
                  className={`flow-stat__value ${
                    balance >= 0 ? 'flow-stat__value--in' : 'flow-stat__value--out'
                  }`}
                >
                  {balance >= 0 ? '+' : '-'}
                  {formatCurrency(Math.abs(balance))}&nbsp;₫
                </p>
              </div>
            </div>

            <div className="flow-legend" aria-hidden>
              <span className="flow-legend__item">
                <span className="flow-swatch flow-swatch--in" />
                Thu nhập
              </span>
              <span className="flow-legend__item">
                <span className="flow-swatch flow-swatch--out" />
                Chi tiêu
              </span>
            </div>

            <FlowChart data={data} compact={compact} />

            <p className="flow-foot">
              Tổng thu nhập và chi tiêu trong kỳ. Một số giao dịch có thể chưa được tính.
            </p>
          </>
        )}
      </div>
    </section>
  )
}
