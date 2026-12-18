# Ideas for the next releases

These are proposals. Each row is a separate change that can be measured and reverted.

## Updates from the TV

Today both apps support [manual updates](install.md#updates). A future **Check for updates** button could show the installed version and the latest release for each app. Let the viewer choose when to download, verify the package name, version and signing certificate, then ask Android to confirm installation. Keep the existing app and settings if the viewer cancels or the connection fails. Test both apps independently, including low storage, mismatched signatures and switching back to the original Home screen.

## First experiments

| Priority | Change | Evidence to collect |
| --- | --- | --- |
| 1 | A **Ready to watch** filter separating recent on-device playback from sampled files and metadata-only matches | Count false positives, expiry and offline behavior |
| 2 | A playback preflight screen for decoder support, audio, subtitles, duration and available resolution | Compare with MediaPlayer results on real files |
| 3 | Restore the exact row, card, search and scroll offset after playback | Navigate back from a deep season or filtered page |
| 4 | Next episode prompt with countdown, cancel and an autoplay-off default | Test missing episodes, season boundaries and Back |
| 5 | Remote button tester with repeat, long-press and missing-key detection | Test two remotes without intercepting system keys |
| 6 | A Home recovery check showing the currently resolved launcher and an available fallback | Confirm no defaults or packages are modified |
| 7 | A bounded artwork cache for slow networks | Compare cold and warm frame times, memory and storage on low-RAM hardware |
| 8 | A second-device compatibility report | Try ARM64, a higher-density display and newer Android permissions |

## More options

| Area | Independent ideas |
| --- | --- |
| Home | Reorder rows, hide apps locally, choose the startup card, optional 12-hour clock |
| Skins | High contrast palette, adjustable density, overscan calibration, text scale preview |
| Accessibility | Spoken focus labels, reduced motion, customizable focus border, caption contrast presets |
| Search | Recent queries with clear history, transliteration, title aliases, optional platform voice input |
| Collections | Local playlists, watched markers, personal ratings, hide finished titles |
| Playback | Per-profile language priority, subtitle timing offset, alternate subtitle encodings, sleep timer |
| Streaming | Retry from bookmark, explain stream failures, low-bandwidth mode, visible buffer health |
| Local library | USB folder picker, read-only network library, sidecar artwork, duplicate detection |
| Diagnostics | Stereo channel check, color test patterns, network latency test, decoder capability list |
| Privacy | Guest profile, clear player history, local-only browsing, redacted support report |
| Engineering | Signed release workflow, reproducible checksums, automated focus regression tests, memory trend reports |

Keep optional tools inside the existing two apps. Avoid persistent services unless measurement shows a clear benefit.
