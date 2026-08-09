## 2024-05-24 - Jetpack Compose Switch Accessibility
**Learning:** In Jetpack Compose, wrapping a `Switch` in a `Row` along with descriptive text creates two separate focusable elements and a small touch target for the switch itself, which is bad for UX and screen readers.
**Action:** Prefer applying `Modifier.toggleable` (with `Role.Switch`) to the parent container (like a `Row`) and setting `onCheckedChange = null` on the inner `Switch` component. This maximizes touch targets and creates a single unified focusable element for screen readers.
