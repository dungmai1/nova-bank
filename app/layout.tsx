import { Analytics } from '@vercel/analytics/next'
import type { Metadata, Viewport } from 'next'
import { Be_Vietnam_Pro } from 'next/font/google'
import { THEME_SCRIPT } from '@/lib/theme'
import './globals.css'
import './affect-theme.css'
import './workspace-variants.css'

const beVietnam = Be_Vietnam_Pro({
  subsets: ['vietnamese', 'latin'],
  weight: ['400', '500', '600'],
  variable: '--font-nova',
  display: 'swap',
})

export const metadata: Metadata = {
  title: 'NOVA BANK: Ngân hàng số',
  description:
    'NOVA BANK: xem số dư, dòng tiền và lịch sử giao dịch trong một nơi rõ ràng.',
  generator: 'v0.app',
}

export const viewport: Viewport = {
  colorScheme: 'light dark',
  themeColor: [
    { media: '(prefers-color-scheme: light)', color: '#f5f6f8' },
    { media: '(prefers-color-scheme: dark)', color: '#14161c' },
  ],
  userScalable: true,
}

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode
}>) {
  return (
    <html lang="vi" className={beVietnam.variable} suppressHydrationWarning>
      <head>
        {/* Applies the saved theme before the first paint. Inline on purpose: a
            module would arrive after the white frame it exists to prevent. */}
        <script dangerouslySetInnerHTML={{ __html: THEME_SCRIPT }} />
      </head>
      <body className="antialiased">
        <a className="skip-link" href="#main">
          Bỏ qua điều hướng
        </a>
        {children}
        {process.env.NODE_ENV === 'production' && <Analytics />}
      </body>
    </html>
  )
}
