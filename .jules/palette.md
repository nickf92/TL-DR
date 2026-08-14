## 2024-05-18 - Expanding Switch Touch Targets in Jetpack Compose
**Learning:** In Jetpack Compose, having a standard `Switch` inside a `Row` requires users to tap the small switch precisely, and screen readers read the switch as a distinct element from the row's description text.
**Action:** Apply `Modifier.toggleable` to the parent `Row` with `role = Role.Switch`, and disable the inner switch's interaction by setting `onCheckedChange = null`. This creates a unified, large touch target and groups the description and switch state for screen readers.
