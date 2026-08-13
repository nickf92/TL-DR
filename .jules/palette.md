## 2024-05-28 - Unified Focus for Jetpack Compose Switches
**Learning:** When using standard `Switch` components within a descriptive `Row` in Jetpack Compose, the switch itself acts as a small, separate focus target, making it difficult to hit and causing screen readers to announce it separately from its description.
**Action:** Always apply `Modifier.toggleable` (with `Role.Switch`) to the parent container (like `Row`) and set `onCheckedChange = null` on the inner `Switch`. This expands the touch target to the full row and unifies the element for screen reading.
