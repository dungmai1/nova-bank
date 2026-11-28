# Affect UI

The `*-clean.tsx` files come from [Affect UI at d9b627b](https://github.com/flohoeller/affectui/tree/d9b627b3a979321423af2aa4be1fb6b9f34dc3b4/components). We added Vietnamese-configurable password visibility labels to `text-field-clean.tsx`; the other files are copied as-is. See [LICENSE](./LICENSE) for Affect UI and [LICENSE-HUGEICONS.md](./LICENSE-HUGEICONS.md) for the bundled Hugeicons glyphs.

Nova maps Affect UI tokens in `app/affect-theme.css`. The login-specific layout and control sizes live in `app/login/login.module.css`. The components do not add runtime dependencies.
