## 2024-05-15 - [Jetpack Compose Toggleable Rows]
**Learning:** For Jetpack Compose a11y, it's essential to apply `Modifier.toggleable` with `Role.Switch` on the parent container of a `Switch` (like a `Row`) and disable interactions on the Switch itself (`onCheckedChange = null`). This creates a larger, unified touch target for all users and a single logical element for screen readers.
**Action:** Use this pattern whenever placing interactive elements like Switches or Checkboxes inside a row with text descriptions in Compose.
