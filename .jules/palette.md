
## 2024-08-01 - [Unify Switch Accessibility]
**Learning:** In Jetpack Compose, applying `Modifier.toggleable(role = Role.Switch)` to a parent container (like a Row) rather than handling state on the inner `Switch` maximizes the touch target and unifies screen reader focus, significantly improving accessibility for toggleable settings.
**Action:** Always prefer setting toggleable states on parent layout containers rather than inner switches or checkboxes, passing `null` to the inner component's `onCheckedChange`.
