# Release audit · Flutter TV 0.7.0 and Binge Watch 0.15

## Verified

- A clean export of the staged sources passed Flutter analysis and 24 tests. Layout and D-pad checks used 720×480, 854×480, 1024×768, 1280×720, 1920×1080 and 3840×2160 virtual displays with unavailable OEM diagnostics. These are launcher widget tests.
- The universal Flutter release build contains ARMv7, ARM64 and x86-64 libraries. Both manifests declare API 24 as the minimum. Package inspection found no mandatory Leanback, Wi-Fi, location, microphone or touchscreen feature. Landscape remains required. The player relies on Android media services.
- On a Sonivision hi352l running Android 9, verified the TV info screen, skin selection, remote keyboard, search, genre and language menus, season selection and runtime visibility. The measured device exposes 474 MiB RAM. See [timings](comparison.md).
- Player release compilation and Android lint completed with zero errors and 24 warnings. The warnings concern English-only UI strings, orientation, backup configuration, target SDK and JavaScript in the embedded YouTube player. That separate activity rejects unrecognized video IDs and disables WebView file and content access.
- Offline container checks covered 51 unique film records in seven collections, episode matching, audio and video samples, range responses, interruption, seeking, and subtitle fixtures.
- The public demo runs Flutter widgets against a fake app list and sample device values. Device captures, catalog exports, vendor packages, credentials and signing keys stay outside the source tree.

## Still open

Only one physical model was available. Confirm installed Home behavior, screen edges, package callbacks, decoder availability, app visibility, WebView and remote microphone routing for each firmware. Test Android 7 and 8 on hardware before recommending those versions. The latest control layout has not had a full-film playback run. The speaker and microphone tests are opt-in and their acoustic performance was not measured.

Catalog search and playback are distinct. Embedded publisher playback, file availability and languages depend on external providers. Successful sample decoding does not prove an entire film or season will play. The largest observed launcher memory sample increased during the cache experiment. Re-run under identical background load before reducing the memory budget.

## Report a TV

Include manufacturer and model, Android version and API, ABI, screen size, whether both launch icons appear, remote keys tested, Home behavior, media formats and a short reproduction. Omit network identifiers and personal details. The hi352l Home and recovery scripts remain specific to that model.
