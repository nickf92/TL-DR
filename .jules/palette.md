## 2024-08-19 - Improve accessibility for switch components
**Learning:** In Jetpack Compose, having a `Switch` inside a `Row` where only the `Switch` handles `onCheckedChange` creates a small touch target and disjointed accessibility experience for screen readers.
**Action:** Apply `Modifier.toggleable` with `Role.Switch` to the parent `Row` (or container) and set the child `Switch`'s `onCheckedChange` to `null`. This maximizes the touch target and creates a single unified focusable element for screen readers.
