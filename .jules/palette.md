## 2024-05-18 - Switch Accessibility in Compose
**Learning:** For Jetpack Compose accessibility and UX, applying `Modifier.toggleable` (with `Role.Switch`) to parent containers (e.g., `Row`) and setting `onCheckedChange = null` on the inner component maximizes touch targets and creates a single unified focusable element for screen readers.
**Action:** Always prefer wrapping `Switch` components in a `toggleable` parent container rather than making only the switch itself toggleable, improving both touch area and screen reader experience.
