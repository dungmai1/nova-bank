/**
 * Browser API client for Nova Bank.
 * The session lives in localStorage when "remember this device" is on and in
 * sessionStorage otherwise. Production should use an httpOnly cookie session
 * issued by a BFF so XSS cannot read the refresh token.
 */

import { recordLogin } from '@/lib/local-history'

export const API_BASE = process.env.NEXT_PUBLIC_API_BASE_URL ?? 'http://localhost:8080'

const ACCESS_TOKEN_KEY = 'nova.access_token'
const REFRESH_TOKEN_KEY = 'nova.refresh_token'
const USER_KEY = 'nova.user'
const REMEMBER_KEY = 'nova.remember'

export interface AuthUser {
  id: string
  phone: string
  email: string
  fullName: string
  status: string
  tier: string
  kycStatus: string
  createdAt: string
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  user: AuthUser
}

export interface Wallet {
  id: string
  name: string
  type: 'PAYMENT' | 'SAVINGS'
  currency: string
  balance: number
  status: string
  createdAt: string
}

export interface WalletsResponse {
  items: Wallet[]
  totalBalance: number
  accountCount: number
  currency: string
}

export interface Counterparty {
  userId: string
  name: string
  phone: string
}

export interface Transfer {
  id: string
  reference: string
  direction: 'OUTGOING' | 'INCOMING'
  counterparty: Counterparty
  amount: number
  currency: string
  status: string
  flagged: boolean
  note: string | null
  createdAt: string
  completedAt: string
  transactionId: string | null
}

export interface TransactionCounterparty {
  userId: string | null
  name: string
  phone: string
}

/** One ledger entry: a transfer, a deposit or an opening balance. */
export interface TransactionItem {
  id: string
  transferId: string | null
  reference: string
  type: 'TRANSFER' | 'DEPOSIT'
  direction: 'INCOMING' | 'OUTGOING'
  counterparty: TransactionCounterparty
  amount: number
  currency: string
  balanceAfter: number
  status: string
  flagged: boolean
  note: string | null
  description: string
  createdAt: string
  completedAt: string
}

export interface TransactionListResponse {
  items: TransactionItem[]
  count: number
  nextCursor: string | null
  totals: { incoming: number; outgoing: number; count: number }
  openingBalance: number
  closingBalance: number
}

export interface TransactionQuery {
  limit?: number
  cursor?: string
  direction?: 'INCOMING' | 'OUTGOING'
  from?: string
  to?: string
  walletId?: string
}

export interface TransferListResponse {
  items: Transfer[]
  count: number
}

export interface SpendingPoint {
  period: string
  label: string
  income: number
  expense: number
}

export interface SpendingResponse {
  range: string
  points: SpendingPoint[]
  currency: string
}

export interface NotificationItem {
  id: string
  kind: 'TRANSACTION' | 'SECURITY'
  title: string
  body: string
  transferId: string | null
  transactionId: string | null
  reference: string | null
  amount: number | null
  currency: string | null
  direction: 'INCOMING' | 'OUTGOING' | null
  counterpartyName: string | null
  readAt: string | null
  createdAt: string
}

export interface NotificationListResponse {
  items: NotificationItem[]
  unreadCount: number
  count: number
}

export class ApiError extends Error {
  status: number
  code?: string
  properties?: Record<string, unknown>

  constructor(message: string, status: number, code?: string, properties?: Record<string, unknown>) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.properties = properties
  }
}

function readStored(key: string): string | null {
  if (typeof window === 'undefined') return null
  return window.sessionStorage.getItem(key) ?? window.localStorage.getItem(key)
}

function isPersistent(): boolean {
  if (typeof window === 'undefined') return true
  return window.localStorage.getItem(REMEMBER_KEY) === '1'
}

export function isPersistentSession(): boolean {
  if (typeof window === 'undefined') return false
  return Boolean(window.localStorage.getItem(ACCESS_TOKEN_KEY))
}

export function getAccessToken(): string | null {
  return readStored(ACCESS_TOKEN_KEY)
}

function getRefreshToken(): string | null {
  return readStored(REFRESH_TOKEN_KEY)
}

export function getStoredUser(): AuthUser | null {
  if (typeof window === 'undefined') return null
  const raw = readStored(USER_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw) as AuthUser
  } catch {
    return null
  }
}

function saveSession(auth: AuthResponse, remember = true): void {
  const target = remember ? window.localStorage : window.sessionStorage
  const other = remember ? window.sessionStorage : window.localStorage
  const values: Record<string, string> = {
    [ACCESS_TOKEN_KEY]: auth.accessToken,
    [REFRESH_TOKEN_KEY]: auth.refreshToken,
    [USER_KEY]: JSON.stringify(auth.user),
  }
  for (const [key, value] of Object.entries(values)) {
    target.setItem(key, value)
    other.removeItem(key)
  }
  if (remember) {
    window.localStorage.setItem(REMEMBER_KEY, '1')
  } else {
    window.localStorage.removeItem(REMEMBER_KEY)
  }
}

export function clearSession(): void {
  if (typeof window === 'undefined') return
  for (const storage of [window.localStorage, window.sessionStorage]) {
    storage.removeItem(ACCESS_TOKEN_KEY)
    storage.removeItem(REFRESH_TOKEN_KEY)
    storage.removeItem(USER_KEY)
  }
  window.localStorage.removeItem(REMEMBER_KEY)
}

async function readError(response: Response): Promise<ApiError> {
  let body: Record<string, any> = {}
  try {
    body = await response.json()
  } catch {
    // non-JSON error (gateway/proxy)
  }
  return new ApiError(
    body.detail ?? `Request failed with status ${response.status}`,
    response.status,
    body?.properties?.code ?? body.code,
    body?.properties ?? body,
  )
}

let refreshing: Promise<boolean> | null = null

async function refreshSession(): Promise<boolean> {
  if (!refreshing) {
    refreshing = (async () => {
      const refreshToken = getRefreshToken()
      if (!refreshToken) return false
      try {
        const response = await fetch(`${API_BASE}/api/v1/auth/refresh`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken }),
        })
        if (!response.ok) {
          clearSession()
          return false
        }
        saveSession((await response.json()) as AuthResponse, isPersistent())
        return true
      } catch {
        return false
      }
    })().finally(() => {
      refreshing = null
    })
  }
  return refreshing
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  headers?: Record<string, string>
  retryOnUnauthorized?: boolean
}

export async function apiFetch<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, headers = {}, retryOnUnauthorized = true } = options
  const token = getAccessToken()

  const response = await fetch(`${API_BASE}${path}`, {
    method,
    cache: 'no-store',
    headers: {
      ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  })

  if (response.status === 401 && retryOnUnauthorized && (await refreshSession())) {
    return apiFetch<T>(path, { ...options, retryOnUnauthorized: false })
  }
  if (!response.ok) {
    throw await readError(response)
  }
  if (response.status === 204) {
    return undefined as T
  }
  return (await response.json()) as T
}

export async function login(
  identifier: string,
  password: string,
  remember = true,
): Promise<AuthResponse> {
  const response = await fetch(`${API_BASE}/api/v1/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ identifier, password }),
  })
  if (!response.ok) {
    throw await readError(response)
  }
  const auth = (await response.json()) as AuthResponse
  saveSession(auth, remember)
  recordLogin(remember ? 'persistent' : 'session')
  return auth
}

export async function logout(): Promise<void> {
  const refreshToken = getRefreshToken()
  try {
    if (refreshToken) {
      await fetch(`${API_BASE}/api/v1/auth/logout`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      })
    }
  } finally {
    clearSession()
  }
}

function toQueryString(query: TransactionQuery): string {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== '') {
      params.set(key, String(value))
    }
  }
  const encoded = params.toString()
  return encoded ? `?${encoded}` : ''
}

export const api = {
  me: () => apiFetch<AuthUser>('/api/v1/users/me'),
  transactions: (query: TransactionQuery = {}) =>
    apiFetch<TransactionListResponse>(`/api/v1/transactions${toQueryString(query)}`),
  transactionById: (id: string) => apiFetch<TransactionItem>(`/api/v1/transactions/${id}`),
  wallets: () => apiFetch<WalletsResponse>('/api/v1/wallets'),
  transfers: (limit = 6) => apiFetch<TransferListResponse>(`/api/v1/transfers?limit=${limit}`),
  transferById: (id: string) => apiFetch<Transfer>(`/api/v1/transfers/${id}`),
  spending: (range: '7d' | '30d' | '3m' | '12m') =>
    apiFetch<SpendingResponse>(`/api/v1/dashboard/spending?range=${range}`),
  notifications: (limit = 50) =>
    apiFetch<NotificationListResponse>(`/api/v1/notifications?limit=${limit}`),
  markNotificationRead: (id: string) =>
    apiFetch<void>(`/api/v1/notifications/${id}/read`, { method: 'POST' }),
  markAllNotificationsRead: () =>
    apiFetch<void>('/api/v1/notifications/read-all', { method: 'POST' }),
  transfer: (payload: { recipientPhone: string; amount: number; note?: string }, idempotencyKey: string) =>
    apiFetch<Transfer>('/api/v1/transfers', {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey },
      body: { ...payload, currency: 'VND' },
    }),
}
