'use client'

import { createContext, useContext } from 'react'
import type { AuthUser } from '@/lib/api'

export interface SessionState {
  profile: AuthUser | null
  loadingProfile: boolean
  profileError: string
  showBalance: boolean
  setShowBalance: (value: boolean) => void
  refreshProfile: () => Promise<void>
}

export const SessionContext = createContext<SessionState | null>(null)

export function useSession(): SessionState {
  const value = useContext(SessionContext)
  if (!value) {
    throw new Error('useSession must be used inside the authenticated app layout')
  }
  return value
}
