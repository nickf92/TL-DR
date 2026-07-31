## 2024-05-15 - Parent Container Toggleable for Jetpack Compose Switches
**Learning:** In Jetpack Compose, relying solely on inner components like `Switch` for toggles creates small touch targets and can disrupt screen reader focus.
**Action:** Always prefer applying `Modifier.toggleable` (with appropriate `Role`, such as `Role.Switch`) to parent containers (e.g., the `Row` holding the text and the switch). Set the inner component `onCheckedChange` to `null` to let the parent handle the interaction.
