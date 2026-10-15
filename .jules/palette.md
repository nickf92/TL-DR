## 2024-03-24 - Improve touch targets for Settings toggles
**Learning:** In Jetpack Compose, wrapping a `Switch` inside a clickable row without using `Modifier.toggleable` limits the touch target to the `Switch` itself and can present disjointed elements to screen readers.
**Action:** Prefer applying `Modifier.toggleable` (with `Role.Switch`) to parent containers (like `Row`) and setting `onCheckedChange = null` on the inner `Switch`. This maximizes touch targets and unifies the focusable element for better accessibility.
