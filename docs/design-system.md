# DariQ visual system

## Direction

The journal opens with a blue–teal illustrated header. The D mark and medical cross appear in the launcher, startup window and app header. Coral is reserved for small decorative accents. Text and controls use Material color roles in both light and dark themes.

| Role | Light palette |
| --- | --- |
| Primary | #2455AC |
| Secondary | #096B78 |
| Decorative accent | #E86C60 |
| Page | #F1F5FB |
| Text | #172943 |

The dark palette uses navy surfaces and lighter blue, teal and coral foregrounds. Brand gradients are used for the journal header and primary actions. Form fields, article text and data tables retain solid surfaces.

## Motion

The system launch icon animates on Android 12 and later. A brief, skippable Compose launch overlay follows the first activity creation. It does not wait for the network. The journal illustration and footer have slow decorative motion. Navigation and button states animate, and loading indicators reflect actual requests. Decorative motion follows the device animator setting.

## References

- [Android splash screens](https://developer.android.com/develop/ui/views/launch/splash-screen)
- [Compose animation guide](https://developer.android.com/develop/ui/compose/animation/quick-guide)
- [Material motion](https://m3.material.io/styles/motion)
- [Material color roles](https://m3.material.io/styles/color/the-color-system/)
- [Compose accessibility defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)

Check the interface on small screens, in both themes and with TalkBack and animations disabled before release.
