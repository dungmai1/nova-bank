'use client'

import { useCallback, useEffect, useMemo, useState } from 'react'
import { useRouter } from 'next/navigation'
import { AlertCircle } from 'lucide-react'
import DashboardHeader from '@/components/dashboard/header'
import DashboardSidebar from '@/components/dashboard/sidebar'
import { SessionContext } from '@/components/app/session'
import { Loading, Skeleton } from '@/components/ui/affect/skeleton-clean'
import {
  ApiError,
  api,
  clearSession,
  getAccessToken,
  logout,
  type AuthUser,
} from '@/lib/api'

const BALANCE_PREFERENCE_KEY = 'nova.show_balance'

export default function AuthenticatedLayout({ children }: { children: React.ReactNode }) {
  const router = useRouter()
  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [showBalance, setShowBalanceState] = useState(true)
  const [profile, setProfile] = useState<AuthUser | null>(null)
  const [loadingProfile, setLoadingProfile] = useState(true)
  const [profileError, setProfileError] = useState('')
  const [ready, setReady] = useState(false)
  const closeSidebar = useCallback(() => setSidebarOpen(false), [])

  const setShowBalance = useCallback((value: boolean) => {
    setShowBalanceState(value)
    window.localStorage.setItem(BALANCE_PREFERENCE_KEY, value ? '1' : '0')
  }, [])

  const refreshProfile = useCallback(async () => {
    setLoadingProfile(true)
    setProfileError('')
    try {
      const me = await api.me()
      setProfile(me)
    } catch (error) {
      if (error instanceof ApiError && (error.status === 401)) {
        clearSession()
        router.replace('/login')
        return
      }
      setProfileError(
        error instanceof ApiError ? error.message : 'Không thể tải hồ sơ người dùng.',
      )
    } finally {
      setLoadingProfile(false)
    }
  }, [router])

  useEffect(() => {
    if (!getAccessToken()) {
      router.replace('/login')
      return
    }

    const stored = window.localStorage.getItem(BALANCE_PREFERENCE_KEY)
    if (stored === '0') setShowBalanceState(false)
    setReady(true)
    refreshProfile()
  }, [refreshProfile, router])

  const handleLogout = async () => {
    await logout()
    router.replace('/login')
  }

  const value = useMemo(
    () => ({
      profile,
      loadingProfile,
      profileError,
      showBalance,
      setShowBalance,
      refreshProfile,
    }),
    [profile, loadingProfile, profileError, showBalance, setShowBalance, refreshProfile],
  )

  if (!ready) {
    return (
      <div className="app-shell">
        <Loading className="app-boot" label="Đang kiểm tra phiên đăng nhập">
          <Skeleton width={120} height={18} />
          <Skeleton width="min(260px, 75vw)" />
          <Skeleton width={180} />
        </Loading>
      </div>
    )
  }

  return (
    <SessionContext.Provider value={value}>
      <div className="app-shell app-shell--workspace">
        <DashboardHeader
          menuOpen={sidebarOpen}
          onMenuClick={() => setSidebarOpen(!sidebarOpen)}
          showBalance={showBalance}
          onToggleBalance={() => setShowBalance(!showBalance)}
          userName={profile?.fullName}
          onLogout={handleLogout}
        />

        <div className="app-body">
          <DashboardSidebar open={sidebarOpen} onClose={closeSidebar} />

          <main className="app-main" id="main">
            <div className="app-container dashboard-main">
              {profileError && (
                <div className="dashboard-alert" role="alert">
                  <span className="dashboard-alert__icon">
                    <AlertCircle size={18} aria-hidden />
                  </span>
                  <div>
                    <p className="dashboard-alert__title">Không tải được hồ sơ.</p>
                    <p>{profileError}</p>
                  </div>
                  <button type="button" className="btn btn--quiet" onClick={refreshProfile}>
                    Thử lại
                  </button>
                </div>
              )}
              {children}
            </div>
          </main>
        </div>
      </div>
    </SessionContext.Provider>
  )
}
