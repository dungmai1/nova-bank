'use client'

import { useEffect, useRef, useState } from 'react'
import { Pause, Play } from 'lucide-react'
import { Button } from '@/components/ui/affect/button-clean'
import styles from './login.module.css'

const artwork = {
  poster: '/nova/login-orbit-poster.webp',
  video: '/nova/login-orbit-preview.mp4',
}

type Playback = 'idle' | 'loading' | 'playing' | 'paused' | 'ended' | 'error'

export default function LoginArtwork() {
  const player = useRef<HTMLVideoElement>(null)
  const [canPlay, setCanPlay] = useState(false)
  const [playback, setPlayback] = useState<Playback>('idle')

  useEffect(() => {
    const media = window.matchMedia('(min-width: 48.001rem) and (prefers-reduced-motion: no-preference)')
    const sync = () => {
      if (!media.matches) {
        player.current?.pause()
        setPlayback('idle')
      }
      setCanPlay(media.matches)
    }
    const pauseHidden = () => {
      if (document.hidden) player.current?.pause()
    }
    sync()
    media.addEventListener('change', sync)
    document.addEventListener('visibilitychange', pauseHidden)
    return () => {
      media.removeEventListener('change', sync)
      document.removeEventListener('visibilitychange', pauseHidden)
    }
  }, [])

  const togglePlayback = async () => {
    const video = player.current
    if (!video) return
    if (playback === 'playing') {
      video.pause()
      return
    }

    setPlayback('loading')
    if (!video.getAttribute('src')) video.src = artwork.video
    else if (playback === 'error') video.load()
    try {
      await video.play()
    } catch {
      if (player.current === video) setPlayback('error')
    }
  }

  const showVideo = playback === 'playing' || playback === 'paused'
  const label = playback === 'playing' ? 'Tạm dừng' : playback === 'paused' ? 'Tiếp tục' : playback === 'ended' ? 'Xem lại' : playback === 'error' ? 'Thử phát lại' : 'Xem chuyển động'

  return (
    <div className={styles.art} data-login-artwork>
      <img src={artwork.poster} alt="" width={768} height={576} decoding="async" className={styles.artMedia} />
      {canPlay && (
        <>
          <video
            ref={player}
            className={styles.artMedia}
            data-visible={showVideo}
            aria-hidden="true"
            preload="none"
            playsInline
            muted
            onPlaying={() => setPlayback('playing')}
            onPause={(event) => {
              const video = event.currentTarget
              if (!video.ended && !video.error && video.currentTime > 0) setPlayback('paused')
            }}
            onEnded={() => setPlayback('ended')}
            onError={() => setPlayback('error')}
          />
          <Button
            variant="secondary"
            size="lg"
            className={styles.artControl}
            loading={playback === 'loading'}
            disabled={playback === 'loading'}
            icon={playback === 'playing' ? <Pause /> : <Play />}
            onClick={togglePlayback}
          >
            {playback === 'loading' ? 'Đang tải video…' : label}
          </Button>
          {playback === 'error' && <span className={styles.artError} role="status">Không phát được video.</span>}
        </>
      )}
    </div>
  )
}
