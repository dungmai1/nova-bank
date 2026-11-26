# Design: Nova Bank

The locked system. Every new screen reads this first; screens share it instead of inventing a look. Change it on purpose, the file is the rule.

## System

- Genre: modern-neobank
- Shape of the first page: app screen (`/login`, `/dashboard`)
- Theme: Coral (dealt 2/3), with the Nova orange brand override. Warm cotton paper, ink, one pressed orange.
- Axes: light and dark / grotesk-sans / warm · posture: restrained
- Signature: the Nova orbit. Wallet balances sit on the dark position board with a 3D orbit (CSS fallback included); the ledger is the product's second object.
- Type: Be Vietnam Pro (400, 500, 600). One family. Numbers use tabular figures.
- Orange is a signal, not a wash: primary action, active nav fill, focus halo, one chart series, the 3D form. Never a full-page gradient or a glowing background.

## Tokens

`app/tokens.css` is the source of truth. Roles:

```css
:root {
  --color-paper: oklch(97.8% 0.006 62);
  --color-paper-2: oklch(95.2% 0.008 62);
  --color-paper-3: oklch(92% 0.01 62);
  --color-ink: oklch(20% 0.014 45);
  --color-ink-2: oklch(29% 0.013 45);
  --color-muted: oklch(46% 0.012 50);
  --color-rule: oklch(89% 0.008 62);
  --color-accent: oklch(66% 0.196 43);       /* Nova orange, fills and the 3D body */
  --color-accent-2: oklch(52% 0.185 38);     /* orange that carries text on paper */
  --color-accent-soft: oklch(95.5% 0.035 55); /* selected nav / focus halo */
  --color-accent-ink: oklch(17% 0.02 40);    /* text on orange */
  --color-focus: oklch(52% 0.185 38);
  --color-board: oklch(21% 0.018 45);        /* the one dark board per screen */
  --color-board-2: oklch(27% 0.02 45);
  --color-board-type: oklch(97% 0.006 70);
  --color-board-muted: oklch(78% 0.01 60);
  --font-display: var(--font-nova), ui-sans-serif, system-ui, sans-serif;
  --font-body: var(--font-display);
  --text-xs: 12.5px; --text-sm: 14px; --text-md: 16px;
  --text-lg: 20px; --text-xl: 24px; --text-2xl: 30px; --text-3xl: 38px;
  --radius-card: 16px; --radius-input: 10px;
  --shadow-card: 0 1px 2px oklch(20% 0.01 40 / 0.05), 0 16px 40px -32px oklch(20% 0.01 40 / 0.28);
  --tracking-display: -0.028em;
  --rail: 232px; --topbar: 72px;
}
```

Spacing is the 8-step scale (`--space-2xs` 4 to `--space-4xl` 144). No raw spacing where a token exists. Durations: `--dur-micro` 120ms, `--dur-short` 220ms. Surfaces use a 1px ring plus a soft 18–40px cast; never a bare hard border alone.

## Dark

The theme is the same system declared twice. `app/tokens.css` holds `:root` (light) and `.dark`; every role token is written out in both, nothing is inverted with a filter.

- Surfaces are warm graphite, not the paper palette flipped. Page `oklch(19% 0.008 55)`, wells and hover `23.5%`, selected `27%`: each step is 1.1–1.2:1, so a sheet, a hovered row and a selected tab still read apart.
- Borders are white at 11% / 20%, not solid greys: one rule colour has to hold on the page, on a sheet and on the board.
- The board stays the separate object of the screen at `oklch(26% 0.014 45)`, a warm panel above the page rather than a hole in it; the hero board adds a second, slightly lighter surface for account rows. Selected navigation is `--color-accent-soft`, not a hard orange rule.
- Orange keeps its hue and lifts one step: `--color-accent` 68% for fills, `--color-accent-2` 78% for text on paper. Signal colours lift to their -400 equivalents. Every text pair passes AA on paper (muted 7.4:1, orange text 8.9:1).
- Shadows deepen about five steps and never carry the seam alone: the 1px rule still separates the sheet from the page.
- Three things are redrawn, not recoloured: fields keep a border and sit on `--color-paper-2`; an inverted control (selected tab) becomes `--color-paper-3` with a hairline instead of a near-white block; floating panels (account and theme menus) rise to `--color-paper-2`.

Mode: Sáng · Tối · Theo hệ thống, from the theme button in the top bar. `system` is the default, the choice is stored under `nova.theme`, and the inline script in `app/layout.tsx` applies it before the first paint so no route flashes white. `@custom-variant dark` keeps Tailwind's `dark:` on the class, not on the operating system.

## Shell

- Top bar: 72px, translucent paper with a backdrop blur and one hairline. Orange mark + wordmark left, pill search and account actions right. Search hides under 64rem.
- Left index rail: 232px on desktop, 8 destinations as icon + 14px sentence-case label in 42px rows; the active row is an `--color-accent-soft` pill, not a left rule. It collapses under 60rem into a 280px off-canvas drawer with backdrop and Escape to close.
- Content: `max-width: 1400px`, 32px gutters, 12 columns, 24px gap. Grid items are `minmax(0, 1fr)`; children get `min-width: 0`.
- One dark board per screen, for position or hero data. Everything else is a paper sheet with a soft edge, never a card inside a card.
- At 1440 the dashboard reads: hero (8) + quick actions (4), ledger (8) + security and notices (4), tip under the ledger, then cash flow (12). The two columns in a row finish at nearly the same height.
- Under 64rem the order becomes position, actions, security, ledger, notices, tip, cash flow, so the primary action stays one scroll from the balance.

## Controls

- Primary: orange fill, `--color-accent-ink` label, 42px, 12px radius, soft orange cast. One per screen. Disabled is a quiet paper fill with muted text, never a faded orange.
- Secondary: paper, 1px rule, same height. Text button for quiet navigation.
- Fields: 48px, 1px `--color-rule-2` border, paper fill, 12px radius; focus is an orange border plus a 4px `--color-accent-soft` halo. Label above, helper line reserved with `min-height: 1lh`.
- Icon buttons: 40px square, 12px radius, with a 44px hit target. Tabs: 34px pill; the active tab is the ink fill.
- Chips: pill, 12px, with a 5px semantic dot for success, warn and error. Success text in a ledger row is a quiet check + label, not a green pill on every row.
- Every control has default, hover, focus-visible, active, disabled. Focus rings never animate. Reduced motion collapses all transitions.
- Tables: one sheet around the table, never a card per row; sentence-case heads, hairline rows, tabular numbers. The recent ledger groups rows by day and leads with a 32px counterparty avatar; phone rows reflow to counterparty + amount, note, status.

## Screens

The authenticated shell wraps every route below; each page owns one `h1` and one job.

| Route | Job |
| --- | --- |
| `/login`, `/forgot-password` | Split sign-in: form on paper, Nova orbit board on the right; recover access through the hotline. |
| `/dashboard` | Balance hero, four quick actions, grouped recent ledger, security, notices and cash flow. |
| `/accounts` | Balance hero and one wallet card per account. |
| `/transfers` | Send money, show the live summary, then the receipt. |
| `/beneficiaries` | People already paid, derived from outgoing transfers. |
| `/transactions`, `/transactions/[id]` | Search the ledger; open one receipt. |
| `/statements` | Period totals and a CSV statement. |
| `/cards` | Card inventory; empty until the bank issues one. |
| `/notifications` | Transaction and session notices; read state is stored server-side. |
| `/profile` | Read-only identity and links to security. |
| `/security`, `/login-history` | KYC, session mode, device history. |
| `/settings` | Display preference and local data controls. |

An empty screen is a state, not a reason to invent a card number, account number or notification. Cards and beneficiaries stay empty until the API has the fact.

## States

Every data region has four: loading (a skeleton in the shape of what is coming), empty (what is missing, why, one line), error (what broke, what to do, retry), full. The dashboard loads profile, wallets, transfers and four spending ranges together; a 401 clears the session and returns to `/login`.

## Three.js

Two scenes live in `components/three/nova-scene.tsx`, loaded with `ssr: false`:

- `orb` on the sign-in board: a faceted orange form, one guide ring, slow rotation. It pauses on hover/focus, has a visible pause control, and is static under reduced motion.
- `orbit` on the position board: one arc per account, arc length proportional to that account's share of the real balance. Hovering an account row lifts its arc. No invented values.

Rules for every future scene: decorative canvas is `aria-hidden`; figures are printed in HTML, never only in WebGL; motion is state, not decoration; reduced motion and off-screen pause; pixel ratio capped at 2; geometries and materials disposed on unmount; no glow, particles or infinite ambient loops without a pause control.

If WebGL is unavailable (older Safari, a low-end device, a headless capture), the scene falls back to a CSS orbit: one warm gradient core and two thin rings. The board never collapses to an empty rectangle.

## Building a new screen

1. Copy the shell from `app/(app)/layout.tsx` and the grid rhythm from `app/(app)/dashboard/page.tsx`: `app-topbar`, `app-rail`, `app-container`, `dash-grid`, then a page header with one `h1`.
2. Open with one job. A settings or detail screen starts with its subject, not a greeting above four stat tiles.
3. Build the main object first (the account, the transfer, the statement), then the controls that act on it.
4. Use one dark board only if the screen has a hero figure worth it. Otherwise stay on paper.
5. Add the four states before adding decoration.
6. Check: 375, 768, 1440, 1920; no horizontal scroll; keyboard tab through every control; status never by colour alone; every label sentence case (the wordmark is the only uppercase lockup).

## Motion

Still by default. State changes use `--dur-micro`; menus and drawers `--dur-short`; no reveals, no parallax except the 3D pointer tilt. Only transform, opacity, colour, border and shadow. Reduced motion is a supported mode, not a fallback.

## Copy

- Vietnamese, second person, plain nouns and real numbers. Currency is `1.234.567 ₫` with a non-breaking space.
- Labels are sentence case. No em dash, en dash, middle-dot meta strings or arrows glued to labels. A status dot must carry a state; it is never decoration.
- One fact once. A balance is not repeated on every card; a tier is not printed in four places.
- Never invent a figure, quote or logo. A missing fact is a text slot, not a sample number.

## Exports

- `app/tokens.css` (Tailwind v4 `@theme`, so `bg-paper`, `text-accent`, `font-display` work).
- `app/globals.css`: the stamp, component recipes and responsive rules.
- Tailwind, DTCG or shadcn token blocks are added here on request.

## Variants

None. A screen that genuinely needs another system amends this file with a `## Variants` section rather than overriding it locally.
