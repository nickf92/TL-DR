## 2024-08-04 - Jetpack Compose Switch Accessibility
**Learning:** In Jetpack Compose, wrapping a `Switch` in a container (like `Row`) without making the container toggleable creates a small touch target and can result in multiple focusable elements for screen readers.
**Action:** Apply `Modifier.toggleable(value, onValueChange, role = Role.Switch)` to the parent container (e.g., `Row`) and set `onCheckedChange = null` on the inner `Switch` component. This maximizes touch targets and creates a single, unified focusable element for screen readers.
