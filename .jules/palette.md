## 2023-10-25 - Improve Switch accessibility in Compose
**Learning:** Setting `Modifier.toggleable(role = Role.Switch)` on a parent element like a `Row` and setting the child `Switch`'s `onCheckedChange` to `null` is an effective accessibility pattern in Compose. It provides a larger touch target and unifies focus for screen readers compared to placing the click handler solely on the `Switch`.
**Action:** Default to applying `Modifier.toggleable` on the parent container for settings toggles rather than just on the `Switch` component.
