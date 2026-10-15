## 2024-05-20 - Jetpack Compose Switch Accessibility
**Learning:** To improve accessibility of Switch components in Jetpack Compose, apply Modifier.toggleable to the parent Row and set onCheckedChange = null on the Switch itself. This expands the touch target and creates a unified focusable element for screen readers.
**Action:** Use Modifier.toggleable with Role.Switch on parent containers for toggleable items.
