## 2024-05-24 - Accessible Switch Pattern in Jetpack Compose
**Learning:** In Jetpack Compose, applying `Modifier.toggleable` with `Role.Switch` to a parent container (like `Row`) and setting `onCheckedChange = null` on the inner `Switch` component is the preferred accessible pattern. This creates a single unified focusable element for screen readers and maximizes the touch target.
**Action:** Always refactor isolated switches with adjacent text into a single `toggleable` parent container for better accessibility.
