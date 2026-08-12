
## 2024-05-24 - Accessible Switch Pattern
**Learning:** When building accessible list items that contain a Switch, relying solely on the Switch's internal toggle area creates a small touch target and forces screen readers to navigate to the Switch explicitly. Jetpack Compose provides a better pattern: applying `Modifier.toggleable` to the parent container (like the Card or Row) with `role = Role.Switch`, and passing `onCheckedChange = null` to the inner `Switch`. This makes the entire row clickable and creates a single, unified accessible element for screen readers.
**Action:** Apply this pattern consistently across all settings screens or list items containing toggle switches. Always ensure `onCheckedChange = null` on the child Switch to avoid duplicate touch/focus targets.
