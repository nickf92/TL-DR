## 2024-05-18 - Jetpack Compose Toggleable Rows
**Learning:** In Jetpack Compose, having a direct `Switch` component limits the touch target to the component itself, which is poor for mobile UX.
**Action:** When a switch is accompanied by text in a `Row`, apply `Modifier.toggleable` with `role = Role.Switch` to the parent `Row` and set `onCheckedChange = null` on the inner `Switch`. This maximizes touch targets and creates a single unified focusable element for screen readers.
