# Nova Bank · Affect UI Clean

Nova Bank is a Vietnamese banking workspace. Use the existing components and layout before inventing a new pattern. Visual changes must not change banking rules, session handling, or the meaning of displayed data.

## Theme

- Use `app/affect-theme.css` for active color roles, the Affect UI token bridge, and shared workspace layout. `app/tokens.css` supplies the type, spacing, and Tailwind utilities; `app/globals.css` contains the existing banking-specific recipes.
- The light canvas is cool gray and cards are white. Dark mode uses graphite surfaces and light ink. Use `--color-accent` for solid primary actions, `--color-accent-2` for links, `--color-accent-soft` for selected navigation, and `--color-focus` for focus indicators. Keep success, warning, and error semantic; always include a text label.
- Be Vietnam Pro is the shared font. Use tabular figures for balances and ledger amounts, and preserve Vietnamese currency and date formatting.
- The desktop app has a 224px grouped rail and a 60px utility bar. Up to 60rem the rail becomes a drawer; closing it returns focus to its trigger. Theme choices are Sáng, Tối, and Theo hệ thống, applied before the first paint.

## Layout and components

- **Sign-in:** use a compact form card and a separate introduction panel. At phone widths, place the form first. Keep the demo autofill, password visibility, and remember-device control separate from the primary submit action.
- **Dashboard:** quick actions first, then balance and cash flow, followed by the ledger and secondary security/notification panels. The wallet summary and cash flow share a row on wide screens and stack in reading order at smaller sizes.
- **Banking pages:** use `PageHeader` for the page title and actions. Keep one main task per page. Transfer details and the live summary sit alongside each other on desktop; tables reflow on phones without hiding the transaction amount or status.
- Use the vendored Clean components in `components/ui/affect/` for buttons, text fields, checkbox, cards, badges, loading placeholders and empty states. Use `EmptyPanel` for a standalone empty region and `EmptyState` directly inside a card or table. Links remain links; use native controls or existing banking components where they carry specific semantics.
- For a data region, design its loading, empty, error, and populated states. An empty account, card, or notification list must never show invented values. Keep error details and recovery actions available.

## Three.js

- Keep live 3D in secondary visual regions: balance allocation and the transfer preview. Sign-in uses a local poster and optional video; the cards screen uses a static illustration instead of a live canvas. Affect UI and native HTML own all forms, labels, balances and controls.
- The renderer is loaded on demand when its region is visible. The allocation and transfer scenes render on demand without a continuous animation loop. On sign-in, the Affect UI playback button loads the video only when pressed; mobile and reduced-motion users get the poster only. Card artwork is labeled as an illustration, not an issued card; the transfer scene never signals completion.
- Use the static CSS illustration when WebGL is unavailable or reduced motion is enabled. Never render the allocation preview when the user hides balances. Keep the canvas out of the accessibility tree and preserve the actual wallet amounts in HTML.

## Checks for new screens

1. Check keyboard order, focus visibility, accessible names, and Escape behavior where relevant.
2. Test desktop and phone widths, both themes, and reduced motion. Avoid horizontal page scrolling.
3. Check that visible status is not communicated by color alone, and that Vietnamese labels and long numbers fit.
4. When changing a form or data view, verify its existing flow against the backend without creating real transactions unless explicitly intended.
