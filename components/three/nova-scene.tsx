'use client'

import { useEffect, useMemo, useRef, useState } from 'react'
import { Pause, Play } from 'lucide-react'
import { Button } from '@/components/ui/affect/button-clean'
import type { NovaRenderer } from './nova-renderer'
import styles from './nova-scene.module.css'

const allocationColors = ['#83aafa', '#79e0d0', '#b3a1ff', '#f4bd82']
const noBalances: number[] = []

export type NovaMode = 'orb' | 'orbit' | 'transfer'

function createArcs(balances: number[]) {
  const total = balances.reduce((sum, value) => sum + (Number.isFinite(value) ? Math.max(0, value) : 0), 0)
  let end = 0

  return balances.flatMap((value, index) => {
    if (!Number.isFinite(value) || value <= 0 || total <= 0) return []
    const start = end
    end += value / total
    return [{ start, end, color: allocationColors[index % allocationColors.length] }]
  })
}

export type NovaArc = ReturnType<typeof createArcs>[number]

export default function NovaScene({ mode = 'orb', balances = noBalances }: {
  mode?: NovaMode
  balances?: number[]
}) {
  const host = useRef<HTMLDivElement>(null)
  const renderer = useRef<NovaRenderer | null>(null)
  const [rendered, setRendered] = useState<{ mode: NovaMode; arcs: NovaArc[] } | null>(null)
  const [paused, setPaused] = useState(false)
  const arcs = useMemo(() => createArcs(balances), [balances])
  const ready = rendered?.mode === mode && rendered.arcs === arcs

  useEffect(() => {
    const element = host.current
    if (!element) return

    const motion = window.matchMedia('(prefers-reduced-motion: reduce)')
    let visible = false
    let failed = false
    let disposed = false
    let pending = false

    const sync = async () => {
      if (disposed || pending || failed) return
      if (motion.matches) {
        renderer.current?.dispose()
        renderer.current = null
        setRendered(null)
        setPaused(false)
        return
      }
      if (renderer.current) {
        renderer.current.setVisible(visible)
        return
      }
      if (!visible) return

      pending = true
      try {
        const { createNovaRenderer } = await import('./nova-renderer')
        if (disposed || motion.matches || !visible) return
        renderer.current = createNovaRenderer(element, mode, arcs, () => {
          failed = true
          renderer.current?.dispose()
          renderer.current = null
          setRendered(null)
        })
        setRendered({ mode, arcs })
      } catch {
        failed = true
        setRendered(null)
      } finally {
        pending = false
      }
    }

    const observer = new IntersectionObserver(([entry]) => {
      visible = entry.isIntersecting
      void sync()
    })
    observer.observe(element)
    motion.addEventListener('change', sync)

    return () => {
      disposed = true
      observer.disconnect()
      motion.removeEventListener('change', sync)
      renderer.current?.dispose()
      renderer.current = null
    }
  }, [mode, arcs])

  const gradient = arcs.map(({ start, end, color }) => `${color} ${start * 100}% ${end * 100}%`).join(', ')

  return (
    <div className={styles.stage} data-nova-scene={mode} data-ready={ready}>
      <div ref={host} className={styles.canvas} aria-hidden="true" />
      {mode === 'orb' ? (
        <div className={styles.orb} aria-hidden="true">
          <span className={styles.ring} />
          <span className={styles.ring} />
          <span className={styles.core} />
        </div>
      ) : mode === 'orbit' ? (
        <div className={styles.orbit} aria-hidden="true" style={{ background: gradient ? `conic-gradient(${gradient})` : undefined }} />
      ) : (
        <div className={styles.transferArt} aria-hidden="true">
          <span /><span />
        </div>
      )}
      {ready && mode === 'orb' && (
        <Button
          variant="secondary"
          className={styles.motion}
          aria-label={paused ? 'Tiếp tục chuyển động 3D' : 'Tạm dừng chuyển động 3D'}
          icon={paused ? <Play /> : <Pause />}
          onClick={() => {
            renderer.current?.setPaused(!paused)
            setPaused(!paused)
          }}
        >
          {paused ? 'Tiếp tục' : 'Tạm dừng'}
        </Button>
      )}
    </div>
  )
}
