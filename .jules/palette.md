## 2024-08-17 - Improved Accessibility for Settings Switches
**Learning:** In Jetpack Compose settings menus with text and switches, users often tap the text instead of the small switch toggle. By making the whole Row `toggleable` and passing the `Role.Switch`, we increase the touch target and create a unified focusable element for screen readers.
**Action:** Use `.toggleable(role = Role.Switch)` on parent containers (like `Row`) instead of standard `Switch` toggling whenever possible in lists to maximize UX and a11y.
