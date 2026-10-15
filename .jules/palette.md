## 2024-05-17 - Accessible Switch Containers
**Learning:** In Jetpack Compose, relying solely on inner `Switch` components for interaction limits touch targets and fragments screen reader focus.
**Action:** Apply `Modifier.toggleable` (with `Role.Switch`) to parent containers and set the inner `Switch`'s `onCheckedChange` to `null` to delegate interaction and unify focus.
