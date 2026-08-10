
## 2024-05-24 - Improve Jetpack Compose Switch Accessibility
**Learning:** For Jetpack Compose settings rows, applying `Modifier.toggleable` with `Role.Switch` to the parent `Row` and disabling `onCheckedChange` on the inner `Switch` maximizes the touch target and creates a single unified focusable element for screen readers.
**Action:** Always apply toggleable modifiers to parent container elements for switches and checkboxes instead of only having the small component itself be interactable.
