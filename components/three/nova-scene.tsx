'use client'

import { useEffect, useRef, useState } from 'react'
import * as THREE from 'three'
import { Pause, Play } from 'lucide-react'

export type NovaMode = 'orb' | 'orbit'

export interface NovaAccount {
  value: number
}

interface NovaSceneProps {
  mode?: NovaMode
  accounts?: NovaAccount[]
  activeIndex?: number
  className?: string
}

/**
 * The only WebGL surface in Nova Bank.
 *
 * - `orb`: the identity mark on the sign-in board. One faceted orange form, one guide ring.
 * - `orbit`: wallet balances as arcs, drawn for real data. Hover a wallet to lift its arc.
 *
 * Decorative by contract: the canvas is aria-hidden and every figure is printed in the
 * surrounding HTML. Motion stops under reduced motion, off screen and on pause.
 * Colours mirror the CSS tokens in app/tokens.css (three.js cannot read oklch()).
 */
const TONE = {
  accent: 0xed5f18,
  cream: 0xf5f1ec,
  muted: 0xb7afaa,
  shadow: 0x1d1614,
}

export default function NovaScene({
  mode = 'orb',
  accounts = [],
  activeIndex = -1,
  className,
}: NovaSceneProps) {
  const hostRef = useRef<HTMLDivElement>(null)
  const pausedRef = useRef(false)
  const hoverRef = useRef(false)
  const activeRef = useRef(activeIndex)
  const [paused, setPaused] = useState(false)
  const [failed, setFailed] = useState(false)
  const accountSignature = accounts.map((account) => account.value).join('|')

  useEffect(() => {
    pausedRef.current = paused
  }, [paused])

  useEffect(() => {
    activeRef.current = activeIndex
  }, [activeIndex])

  useEffect(() => {
    const host = hostRef.current
    if (!host) return

    let renderer: THREE.WebGLRenderer
    try {
      renderer = new THREE.WebGLRenderer({
        alpha: true,
        antialias: true,
        powerPreference: 'high-performance',
      })
    } catch {
      setFailed(true)
      return
    }

    const reduceMotionQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
    let reduceMotion = reduceMotionQuery.matches
    let visible = true
    let raf = 0
    let disposed = false

    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2))
    renderer.setClearColor(TONE.shadow, 0)
    renderer.outputColorSpace = THREE.SRGBColorSpace
    renderer.toneMapping = THREE.ACESFilmicToneMapping
    renderer.toneMappingExposure = 1.05
    renderer.domElement.setAttribute('aria-hidden', 'true')
    host.appendChild(renderer.domElement)

    const scene = new THREE.Scene()
    const camera = new THREE.PerspectiveCamera(38, 1, 0.1, 100)
    camera.position.set(0, 0, 6.2)

    scene.add(new THREE.AmbientLight(0xfff1e6, 0.7))
    const key = new THREE.DirectionalLight(0xfff6ee, 2.7)
    key.position.set(-4, 5, 6)
    scene.add(key)
    const rim = new THREE.DirectionalLight(TONE.accent, 2.4)
    rim.position.set(4, -2, -3)
    scene.add(rim)
    const fill = new THREE.PointLight(TONE.cream, 12, 12, 2)
    fill.position.set(0, 2.4, 3)
    scene.add(fill)

    const group = new THREE.Group()
    scene.add(group)

    const interactiveMeshes: THREE.Mesh[] = []
    const baseRotations: number[] = []
    const disposables: Array<THREE.BufferGeometry | THREE.Material> = []
    let baseTilt = 0

    const track = <T extends THREE.BufferGeometry | THREE.Material>(item: T): T => {
      disposables.push(item)
      return item
    }

    if (mode === 'orb') {
      baseTilt = 0.12
      const geometry = track(new THREE.IcosahedronGeometry(1.32, 1))
      const material = track(
        new THREE.MeshStandardMaterial({
          color: TONE.accent,
          roughness: 0.34,
          metalness: 0.42,
          flatShading: true,
        }),
      )
      const orb = new THREE.Mesh(geometry, material)
      orb.rotation.z = 0.24
      group.add(orb)
      interactiveMeshes.push(orb)
      baseRotations.push(orb.rotation.z)

      const edgeGeometry = track(new THREE.EdgesGeometry(geometry, 8))
      const edgeMaterial = track(
        new THREE.LineBasicMaterial({
          color: TONE.cream,
          transparent: true,
          opacity: 0.3,
        }),
      )
      orb.add(new THREE.LineSegments(edgeGeometry, edgeMaterial))

      const guideGeometry = track(new THREE.TorusGeometry(1.92, 0.012, 8, 180))
      const guideMaterial = track(
        new THREE.MeshBasicMaterial({
          color: TONE.cream,
          transparent: true,
          opacity: 0.42,
        }),
      )
      const guide = new THREE.Mesh(guideGeometry, guideMaterial)
      guide.rotation.x = Math.PI / 2.55
      guide.rotation.y = -0.35
      group.add(guide)
    } else {
      baseTilt = 0.08
      const values = accounts.map((account) => Math.max(0, account.value))
      const total = values.reduce((sum, value) => sum + value, 0) || 1
      const tones = [TONE.accent, TONE.cream, TONE.muted]
      const shown = values.slice(0, 3)

      shown.forEach((value, index) => {
        const share = Math.max(0.06, value / total)
        const radius = 1.08 + index * 0.38
        const arc = Math.min(Math.PI * 2 - 0.16, Math.max(0.35, Math.PI * 2 * share))
        const start = -Math.PI / 2 + index * 0.75

        const guideGeometry = track(new THREE.TorusGeometry(radius, 0.005, 6, 180))
        const guideMaterial = track(
          new THREE.MeshBasicMaterial({
            color: TONE.cream,
            transparent: true,
            opacity: 0.16,
          }),
        )
        const guide = new THREE.Mesh(guideGeometry, guideMaterial)
        guide.rotation.x = Math.PI / 3.1
        guide.rotation.z = start
        group.add(guide)

        const geometry = track(new THREE.TorusGeometry(radius, 0.055 - index * 0.008, 12, 120, arc))
        const material = track(
          new THREE.MeshStandardMaterial({
            color: tones[index] ?? TONE.muted,
            roughness: 0.3,
            metalness: 0.35,
            emissive: TONE.accent,
            emissiveIntensity: 0,
          }),
        )
        const arcMesh = new THREE.Mesh(geometry, material)
        arcMesh.rotation.x = Math.PI / 3.1
        arcMesh.rotation.z = start
        group.add(arcMesh)
        interactiveMeshes.push(arcMesh)
        baseRotations.push(start)
      })
    }

    const setSize = () => {
      const width = host.clientWidth
      const height = host.clientHeight
      if (!width || !height) return
      renderer.setSize(width, height, false)
      camera.aspect = width / height
      camera.updateProjectionMatrix()
    }
    setSize()

    const resizeObserver = new ResizeObserver(setSize)
    resizeObserver.observe(host)

    const pointer = { x: 0, y: 0 }
    const target = { x: 0, y: 0 }

    const onPointerMove = (event: PointerEvent) => {
      const rect = host.getBoundingClientRect()
      target.x = ((event.clientX - rect.left) / rect.width - 0.5) * 2
      target.y = ((event.clientY - rect.top) / rect.height - 0.5) * 2
    }
    const onPointerEnter = () => {
      hoverRef.current = true
    }
    const onPointerLeave = () => {
      hoverRef.current = false
      target.x = 0
      target.y = 0
    }
    const onFocusIn = () => {
      hoverRef.current = true
    }
    const onFocusOut = () => {
      hoverRef.current = false
    }
    const onMotionChange = (event: MediaQueryListEvent) => {
      reduceMotion = event.matches
    }

    host.addEventListener('pointermove', onPointerMove)
    host.addEventListener('pointerenter', onPointerEnter)
    host.addEventListener('pointerleave', onPointerLeave)
    host.addEventListener('focusin', onFocusIn)
    host.addEventListener('focusout', onFocusOut)
    reduceMotionQuery.addEventListener('change', onMotionChange)

    const intersection = new IntersectionObserver(([entry]) => {
      visible = entry.isIntersecting
    })
    intersection.observe(host)

    const clock = new THREE.Clock()

    const render = () => {
      if (disposed) return
      raf = requestAnimationFrame(render)
      if (!visible) return

      const delta = Math.min(clock.getDelta(), 0.05)
      const time = clock.elapsedTime
      const moving = !reduceMotion && !pausedRef.current

      if (moving && !hoverRef.current) {
        if (mode === 'orb') {
          group.rotation.y += delta * 0.16
          group.rotation.x = baseTilt + Math.sin(time * 0.22) * 0.035
        } else {
          group.rotation.y += delta * 0.05
          group.rotation.x = baseTilt
        }
      }

      if (!reduceMotion) {
        const damping = 1 - Math.pow(0.001, delta)
        pointer.x += (target.x - pointer.x) * damping
        pointer.y += (target.y - pointer.y) * damping
        camera.position.x = pointer.x * 0.34
        camera.position.y = -pointer.y * 0.26
        camera.lookAt(0, 0, 0)
      }

      interactiveMeshes.forEach((mesh, index) => {
        const material = mesh.material as THREE.MeshStandardMaterial
        const active = index === activeRef.current
        const targetEmissive = active ? 0.34 : 0
        const targetScale = active ? 1.015 : 1
        material.emissiveIntensity += (targetEmissive - material.emissiveIntensity) * 0.12
        mesh.scale.x += (targetScale - mesh.scale.x) * 0.12
        mesh.scale.y += (targetScale - mesh.scale.y) * 0.12
        mesh.scale.z += (targetScale - mesh.scale.z) * 0.12
        if (mode === 'orbit') {
          mesh.rotation.z = baseRotations[index]
        }
      })

      renderer.render(scene, camera)
    }
    render()

    return () => {
      disposed = true
      cancelAnimationFrame(raf)
      resizeObserver.disconnect()
      intersection.disconnect()
      reduceMotionQuery.removeEventListener('change', onMotionChange)
      host.removeEventListener('pointermove', onPointerMove)
      host.removeEventListener('pointerenter', onPointerEnter)
      host.removeEventListener('pointerleave', onPointerLeave)
      host.removeEventListener('focusin', onFocusIn)
      host.removeEventListener('focusout', onFocusOut)
      disposables.forEach((item) => item.dispose())
      renderer.dispose()
      if (renderer.domElement.parentElement === host) {
        host.removeChild(renderer.domElement)
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [mode, accountSignature])

  return (
    <div className={className ? `nova-stage ${className}` : 'nova-stage'} ref={hostRef}>
      {failed && (
        <div className={`nova-fallback nova-fallback--${mode}`} aria-hidden>
          <span className="nova-fallback__core" />
          <span className="nova-fallback__ring" />
          <span className="nova-fallback__ring nova-fallback__ring--2" />
        </div>
      )}
      {!failed && mode === 'orb' && (
        <button
          type="button"
          className="nova-stage__pause"
          aria-pressed={paused}
          aria-label={paused ? 'Tiếp tục chuyển động' : 'Tạm dừng chuyển động'}
          onClick={() => setPaused((value) => !value)}
        >
          {paused ? <Play size={16} aria-hidden /> : <Pause size={16} aria-hidden />}
        </button>
      )}
    </div>
  )
}
