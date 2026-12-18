# Dark dashboard and phone mirroring

Release 0.4.2+6 on Sonivision hi352l, Android API 28, 32-bit ARM, 1280 × 720.

## Remote navigation

The dashboard shows three rows at once and keeps one neighboring row on each side during movement. The large cards remember which column or row the D-pad entered from. Press Down to reveal more apps and Back on a lower row to jump to the start. All apps still opens the separate library. TV controls is on the bottom left of the first view when both mirroring shortcuts are available.

## Motion and cost

Only the focused card loads a clip after a 230 ms delay. All six locally authored animations are 64 × 64 vector compositions with 16 frames at 18 fps. There is no loop. Reduced motion also disables the row transition.

| Device check | Observation |
| --- | --- |
| Release APK | 13,106,641 bytes, up from 11,988,865 bytes |
| First launch after install | Android TotalTime 2,201 ms |
| Process PSS | 43,025 KiB four seconds after launch, 37,395 KiB after the Cast card animation, 41,885 KiB after scrolling |
| SurfaceFlinger | 20 new presentations including focus and motion, followed by zero new presentations over four idle seconds |
| Remote | Scrolled to the final row, returned to the top and reopened Cast screen |
| Checks | 12 tests and static analysis passed, including drawing different frames of every clip |

The previous release measured 50,671 KiB shortly after install. These snapshots are sensitive to memory pressure and cached pages. They do not isolate the animation overhead or establish a reduction in memory use. The clock can still repaint when the minute changes.

## Casting checks

The dashboard detects installed receiver activities and uses the same explicit launch path as the app library. The owner confirmed that Miracast opened its waiting screen. The Wi-Fi ADB connection dropped during this launch. Exit the receiver and check the TV network address before reconnecting if needed.

1001 TVs opened its first-run agreement. Review it on the TV before pairing. Neither a live phone stream nor native AirPlay or Google Cast discovery was verified. See the [phone setup steps](../README.md#cast-screen).
