## 2024-06-25 - Improve Switch touch targets in Settings
**Learning:** In Jetpack Compose, having a Switch inside a Row often results in a fragmented touch target, forcing users to tap exactly on the Switch component. Screen readers also treat them as separate elements.
**Action:** When adding Switches to lists, apply `Modifier.toggleable` with `Role.Switch` to the parent `Row` and set `onCheckedChange = null` on the inner `Switch`. This unifies the element for screen readers and maximizes the touch area to the full bounds of the Row.
