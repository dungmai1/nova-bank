import * as THREE from 'three'
import type { NovaArc, NovaMode } from './nova-scene'

export type NovaRenderer = {
  setVisible: (visible: boolean) => void
  setPaused: (paused: boolean) => void
  dispose: () => void
}

function tile(width: number, height: number, color: number) {
  const x = width / 2
  const y = height / 2
  const r = 0.14
  const outline = new THREE.Shape()
  outline.moveTo(-x + r, -y)
  outline.lineTo(x - r, -y)
  outline.quadraticCurveTo(x, -y, x, -y + r)
  outline.lineTo(x, y - r)
  outline.quadraticCurveTo(x, y, x - r, y)
  outline.lineTo(-x + r, y)
  outline.quadraticCurveTo(-x, y, -x, y - r)
  outline.lineTo(-x, -y + r)
  outline.quadraticCurveTo(-x, -y, -x + r, -y)
  return new THREE.Mesh(
    new THREE.ExtrudeGeometry(outline, { depth: 0.08, bevelSize: 0.038, bevelThickness: 0.034, bevelSegments: 2 }),
    new THREE.MeshStandardMaterial({ color, roughness: 0.43, metalness: 0.24 }),
  )
}

export function createNovaRenderer(host: HTMLElement, mode: NovaMode, arcs: NovaArc[], onLost: () => void): NovaRenderer {
  const renderer = new THREE.WebGLRenderer({ alpha: true, antialias: true, powerPreference: 'low-power' })
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.5))
  renderer.setClearColor(0x000000, 0)
  renderer.outputColorSpace = THREE.SRGBColorSpace
  renderer.toneMapping = THREE.ACESFilmicToneMapping
  host.appendChild(renderer.domElement)

  const scene = new THREE.Scene()
  const camera = new THREE.OrthographicCamera(-2.1, 2.1, 2.1, -2.1, 0.1, 20)
  camera.position.set(0, 0, 7)
  const group = new THREE.Group()
  scene.add(group)

  const core = new THREE.Group()
  if (mode === 'orb') {
    scene.add(new THREE.HemisphereLight(0xd8e7ff, 0x252847, 1.7))
    const key = new THREE.DirectionalLight(0xdae9ff, 3)
    key.position.set(-3, 4, 5)
    scene.add(key)
    const rim = new THREE.DirectionalLight(0x68eed9, 2.2)
    rim.position.set(4, -1, -2)
    scene.add(rim)

    const geometry = new THREE.IcosahedronGeometry(1.13, 0)
    const shape = new THREE.Mesh(geometry, new THREE.MeshStandardMaterial({
      color: 0x7e9ae0, roughness: 0.38, metalness: 0.22, flatShading: true,
    }))
    shape.add(new THREE.LineSegments(
      new THREE.EdgesGeometry(geometry),
      new THREE.LineBasicMaterial({ color: 0xc1dcff, transparent: true, opacity: 0.48 }),
    ))
    core.add(shape)
    core.rotation.set(0.27, 0.45, 0.22)
    group.add(core)

    const ring = (radius: number, color: number, rotation: [number, number, number]) => {
      const mesh = new THREE.Mesh(
        new THREE.TorusGeometry(radius, 0.014, 6, 96),
        new THREE.MeshBasicMaterial({ color, transparent: true, opacity: 0.65, toneMapped: false }),
      )
      mesh.rotation.set(...rotation)
      group.add(mesh)
    }
    ring(1.57, 0x9abaff, [0.82, 0.5, -0.3])
    ring(1.79, 0x76d9d1, [1.2, -0.46, 0.2])
  } else if (mode === 'orbit') {
    group.rotation.set(0.57, 0, 0)
    scene.add(new THREE.HemisphereLight(0xf0f5ff, 0x667490, 1.65))
    const light = new THREE.DirectionalLight(0xe0f3ff, 1.8)
    light.position.set(-2, 4, 5)
    scene.add(light)
    arcs.forEach(({ start, end, color }) => {
      const arc = new THREE.Mesh(
        new THREE.TorusGeometry(1.45, 0.24, 16, 96, (end - start) * Math.PI * 2),
        new THREE.MeshStandardMaterial({ color, roughness: 0.52, metalness: 0.05 }),
      )
      arc.rotation.z = Math.PI / 2 - end * Math.PI * 2
      group.add(arc)
    })
    const guide = new THREE.Mesh(
      new THREE.TorusGeometry(1.05, 0.018, 6, 64),
      new THREE.MeshBasicMaterial({ color: 0x526586, toneMapped: false }),
    )
    group.add(guide)
  } else {
    scene.add(new THREE.HemisphereLight(0xe7efff, 0x586382, 1.9))
    const light = new THREE.DirectionalLight(0xddedff, 2.8)
    light.position.set(-2, 4, 5)
    scene.add(light)

    const source = tile(0.78, 0.78, 0x5d78cb)
    source.position.set(-1.36, -0.38, 0.05)
    source.rotation.set(-0.25, 0.3, 0.17)
    const target = tile(0.78, 0.78, 0x5ed9c4)
    target.position.set(1.36, 0.37, -0.08)
    target.rotation.set(-0.22, 0.3, 0.17)
    const from = new THREE.Vector3(-0.98, -0.34, 0.2)
    const to = new THREE.Vector3(0.87, 0.33, 0.12)
    const connection = new THREE.CubicBezierCurve3(
      from, new THREE.Vector3(-0.42, 0.68, 0.6), new THREE.Vector3(0.24, -0.48, 0.45), to,
    )
    group.add(source, target, new THREE.Mesh(
      new THREE.TubeGeometry(connection, 40, 0.038, 8, false),
      new THREE.MeshBasicMaterial({ color: 0xafbfff, toneMapped: false }),
    ))
  }

  let visible = true
  let paused = false
  let frame = 0
  let lastTime = 0

  const schedule = () => {
    if (mode === 'orb' && visible && !paused && !document.hidden && !frame) {
      frame = requestAnimationFrame(animate)
    }
  }

  function animate(time: number) {
    frame = 0
    const seconds = lastTime ? Math.min((time - lastTime) / 1000, 0.05) : 0
    lastTime = time
    core.rotation.y += seconds * 0.23
    renderer.render(scene, camera)
    schedule()
  }

  const sync = () => {
    if (paused || !visible || document.hidden) {
      cancelAnimationFrame(frame)
      frame = 0
      lastTime = 0
    } else {
      schedule()
    }
  }

  const resize = () => {
    const { clientWidth: width, clientHeight: height } = host
    if (!width || !height) return
    renderer.setSize(width, height, false)
    const aspect = width / height
    const halfHeight = 2.05 * Math.max(1, 1 / aspect)
    camera.top = halfHeight
    camera.bottom = -halfHeight
    camera.left = -halfHeight * aspect
    camera.right = halfHeight * aspect
    camera.updateProjectionMatrix()
    renderer.render(scene, camera)
  }

  const sizeObserver = new ResizeObserver(resize)
  sizeObserver.observe(host)
  renderer.domElement.addEventListener('webglcontextlost', onLost)
  document.addEventListener('visibilitychange', sync)
  resize()
  schedule()

  return {
    setVisible(value) {
      visible = value
      sync()
    },
    setPaused(value) {
      paused = value
      sync()
    },
    dispose() {
      cancelAnimationFrame(frame)
      sizeObserver.disconnect()
      document.removeEventListener('visibilitychange', sync)
      renderer.domElement.removeEventListener('webglcontextlost', onLost)
      scene.traverse((object) => {
        if (object instanceof THREE.Mesh || object instanceof THREE.LineSegments) {
          object.geometry.dispose()
          if (Array.isArray(object.material)) object.material.forEach((material) => material.dispose())
          else object.material.dispose()
        }
      })
      renderer.dispose()
      renderer.forceContextLoss()
      renderer.domElement.remove()
    },
  }
}
