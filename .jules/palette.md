
## 2024-05-18 - Unify Switch Focus and Expand Touch Targets in Jetpack Compose
**Learning:** For accessibility in Jetpack Compose, relying purely on the inner `Switch` component leads to smaller touch targets and disjointed screen reader focus if the label is outside.
**Action:** Always apply `Modifier.toggleable` with `Role.Switch` to the parent container (e.g., `Row`) and pass `onCheckedChange = null` to the inner `Switch`. This maximizes the touch area and creates a single unified focusable element for screen readers.
