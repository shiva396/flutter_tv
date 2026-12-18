# Binge Watch

Binge Watch is an optional Android TV player. Flutter TV discovers it as a Leanback activity and puts it first in Quick launch. It retains the Film Room package ID and existing bookmarks.

## In development · 0.16

Choose **Ready** to browse Archive files checked in the past seven days. **Played on this TV** uses local playback records created after the player clock advanced with video dimensions and an audio track. **Sample checks** uses the optional imported index. **Recent checks** combines them and prefers local evidence for the same item and episode. A sample may also be available for a file played here.

Opening Ready clears the category filters. Search still includes discovery results. A recent check cannot guarantee that the source is still online or that the full video will play. The player rechecks the file when opened. Back returns to Home.

## Collections

The default Home carousel uses the latest checked films, or featured titles when that index is empty. Seven curated groups supply 51 searchable films. The app reads title metadata from [collections.json](src/main/res/raw/collections.json), sourced from [Cinemeta](https://v3-cinemeta.strem.io/manifest.json). Artwork requests use the title ID at images.metahub.space. The UI prefers local artwork when supplied. Genre filters include discovery titles. The Audio filter requires known audio metadata, so it excludes unverified editions. Search can also return live provider results.

**Discover** and **Find sources** indicate metadata matches. Only an available, compatible source can start playback. The on-device file checks expire. No private check results or artwork are distributed with the app.

## Free publisher channels

Tamil, Hindi and world rows include selected movies and episodes. On each cold launch, Binge Watch also checks the public YouTube Atom feeds of Vicky Cinemas, TVF, Flix For Free and Saregama Dice. New uploads lists up to five matches per channel. The app filters by title, so clips can slip through and upload dates can differ from release dates. Search includes loaded titles. Saved entries survive feed rotation.

Publisher videos play through the [YouTube IFrame API](https://developers.google.com/youtube/iframe_api_reference) in a separate Android WebView process. YouTube provides the video, advertising, language options and adaptive resolution. Region, device, sign-in or embedding restrictions can prevent playback. Menu opens the watch page in a browser. These titles do not use native bookmarks.

OK toggles playback and Left / Right seek ten seconds. Down switches to browser controls. Up / Down move keyboard focus, OK selects and Back exits that mode. Available controls depend on the embedded player and system WebView.

## Native player and catalog controls

Left and Right change the featured title on Home. Up reaches the filters, search icon and My list. Down reaches movie cards. During native playback, OK reveals the controls. The middle button toggles playback. Select its neighbors to skip ten seconds. Audio, subtitles and settings are on the right.

For genre and summary metadata, run `python3 native-player/checks/browse.py < discovery-local/checked.jsonl > discovery-local/browse.jsonl`. This sends title IDs to Cinemeta. Copy browse.jsonl beside checked.jsonl in the app’s Movies directory. Optional local thumb/tt*.jpg backdrops take priority over online artwork. Metadata alone never creates a playable entry.


| Control | Action |
| --- | --- |
| D-pad | Move between rows, film cards and the top navigation |
| OK | Start a film, reveal the hidden control bar or activate the focused button |
| Hold OK on a card | Add or remove it from My list |
| Left / Right | Move between on-screen buttons |
| Up / Down during playback | Focus Play or Audio |
| Menu or Info | Audio, subtitles, caption size, quality, volume, restart or exit |
| Back | Dismiss a menu or control bar, then return to the catalog |

Choose the magnifying glass. The floating keyboard supports letters, digits, spaces, hyphen and ampersand. Select Enter next to M to submit, or Back to cancel. Search sends the submitted title to Cinemeta and Internet Archive and also checks the local library and loaded channel catalogs. Bookmarks and saved titles stay on the device. Backing out of a native stream saves progress. Reaching the end clears the bookmark.

## Subtitles

During playback press OK to reveal the controls. Select Subtitles or Audio with Left / Right, then OK. Use the −10 s, +10 s, −1 min and +1 min buttons to seek. More includes subtitle size, player volume and a confirmation before restarting. Choose a track with Up / Down and press OK. Reopen the menu to change another track. The app remembers the selected index, type and language per catalog title. Select **Captions off** to hide it. The TV must expose the embedded track to Android MediaPlayer. For a separate UTF-8 SubRip file, put `Film.srt` beside `Film.mp4` in the app-specific Movies directory before opening the video. Select **Captions · External SRT**. The limit is 2 MiB. For a direct network film use its catalog ID, such as `friday.srt`, in the same directory. Document-picker videos do not have a stable catalog ID.

YouTube playback requests captions on startup when the publisher provides them. Its player manages languages separately.

## Personal streams

Place a single HTTPS media link in a UTF-8 file named `Film.strm` in the app-specific Movies directory. Use letters, digits, spaces, underscores or hyphens for the title. On the next launch, look under **Library**. The native decoder handles the link directly. Availability, seeking, subtitle formats and audio support depend on the server and TV. Keep private links off public repositories.

## Sources and limits

- The [Blender Open Movies channel](https://video.blender.org/c/blender_open_movies/videos) supplies recent uploads via the [PeerTube API](https://docs.joinpeertube.org/api-rest-reference/api/operations/getvideos.html). The client requests up to 40 entries, filters for CC BY or CC BY-SA and prefers an MP4 near 720p with audio. Upload dates can differ from release dates.
- [Internet Archive search](https://archive.org/advancedsearch.php) returns title matches from the video catalog in pages of 24. Select a result to check available public MP4 and MKV files up to 1080p through the [metadata API](https://archive.org/developers/metadata.html). Choose by resolution, runtime and size. The catalog includes third-party uploads without license labels. A search hit does not verify rights, language, completeness or compatibility. Bookmarks are shared across versions of an item.
- Featured links include [His Girl Friday](https://archive.org/details/HisGirlFriday), [Steamboat Bill, Jr.](https://archive.org/details/SteamboatBillJr), [The General](https://archive.org/details/TheGeneral1926) and [Big Buck Bunny](https://archive.org/details/BigBuckBunny_328) © Blender Foundation, [CC BY 3.0 US](https://creativecommons.org/licenses/by/3.0/us/).
- A device with an Android document picker can open a local video. The catalog also lists MP4 files with simple filenames in the app-specific Movies directory. A locally adapted copy of [Singularity](https://studio.blender.org/projects/singularity/pages/licensing/) can be recognized by its PeerTube UUID as the filename. The test copy was resized to 854 × 358 and mixed to stereo. (CC) Blender Foundation | studio.blender.org, [CC BY-SA](https://creativecommons.org/licenses/by-sa/4.0/).
- No films, accounts, browser engine or subscription services are bundled. The catalog is limited to connected sources. Captions and language choices require tracks exposed by the TV decoder.

## Development build

Use JDK 21, Android SDK platform 37.2 and the Gradle wrapper generated by the Flutter project. From the repository root run the following commands with the authorized TV selected.

```sh
android/gradlew -p native-player assembleRelease
adb -s "$ANDROID_SERIAL" install -r native-player/build/outputs/apk/release/NativePlayer-release.apk
```

The optimized APK uses the local development signing key. Direct streams play through Android VideoView. Thumbnail downloads use two workers and a small memory cache. Closing the catalog shuts down its image queue.

## Device checks

The hi352l loaded the channel and played Spring. Searching WAR by D-pad returned War of the Robots. Android reported a 5,999,733 ms duration, an active audio track and 25,628 KiB process PSS at one playback checkpoint. This excludes external media services. A two-track test clip verified track selection. The General resumed near minute 75 in an earlier build. Network startup and seeking can take tens of seconds. These checks do not establish uninterrupted playback of an entire film.


During the 0.6 device checks, Spring resumed at 103 seconds with a 1718 × 720 video stream and an active Android audio session. Dear Tenant E1 reported YouTube quality `large` during one sample. The TV accepted simulated remote pause and resume events. An active audio session alone cannot establish speaker output or available dubs.

## Playback engine

For Archive results, choose a file from **Select video quality**. While playing, open **Menu → Quality & connection** to switch versions or retry directly. The buffered transport requests three 1 MiB ranges ahead per connection, retries an interrupted range twice and validates offsets against the file size. It uses an ephemeral loopback port with a random path. Remote media still uses HTTPS. No movie file is stored on disk by the transport. Direct playback is the default. The app remembers manual connection choices and falls back to direct playback after a prolonged buffer stall. This is progressive playback, with manual quality selection. Network throughput and the TV decoder still determine whether playback keeps up.

Run the deterministic network tests from the repository root with a JDK. They use a simulated upstream and local sockets, including a truncated response and a seek beyond 2 GiB.

```sh
out=$(mktemp -d)
javac -d "$out" native-player/src/main/java/dev/shiva/player/StreamBuffer.java native-player/checks/BufferCheck.java
java -ea -cp "$out" dev.shiva.player.BufferCheck
```

## Search and playback

Search submits the title to Cinemeta for movie and series metadata and Internet Archive for video listings. It also searches already loaded titles on the TV. No separate server, API key or Typesense process is required. A five-query, two-minute memory cache avoids repeating Archive searches when picking a title. The index does not promise availability or a particular language.

- **Movies** opens possible sources for that title. Check the year and language in the source label, then select a file by runtime and quality.
- **Series** opens seasons and episodes. Only files or listings with recognizable episode labels can be matched reliably. Compilations and titles without episode tags may be missing.
- **Internet Archive** lists video candidates separately. Public uploader metadata can be inaccurate. The app checks the selected file's first bytes and partial HTTP response before opening it. A matching header is insufficient to prove decoding or sustained playback.
- **Library** includes the loaded channel feeds, saved personal streams, local videos and open films. Hold OK to save a card to My list.
- Playback uses a short-lived native control strip. Menu or Info opens audio, subtitles and quality. Use OK to reveal controls, then arrows to focus and OK to select. If a buffered connection stalls, try **Quality & connection → Retry direct stream** or switch to a smaller file.

### Container checks

Run `sh native-player/checks/check.sh` from the project root. The test container runs offline after building its image. With `--live` the test also submits a fixed sample of public title queries, uses a heuristic candidate picker, and requests media through the Java buffer. It checks for a decoded video frame and audio frame using FFmpeg. The live picker is a source diagnostic, independent of the Android UI ranking. Review titles for wrong matches. Temporary frame hashes stay in the disposable container.

## Checked files

Use Movies or Series, then combine genre and audio filters. Select a series to choose from available seasons and episodes. Back clears the current view. The carousel follows the latest file checks, so an older title can appear first. In search results use **Movies & seasons** to browse matching checked files. Previous and Next page through twelve checked cards at a time. Each card identifies one file. Series cards identify one episode. Press Menu or Info on a card for the full track list and other versions. OK rechecks the public listing, exact filename, episode and media header before opening the native player. If the check fails, the app offers the ordinary version picker. A changed or unavailable source may still fail.

- **Sample decoded** means FFmpeg decoded both a video frame and an audio frame on the development machine. Language tags come from the file. No caption tag means none was detected in the sample.
- **Played here** means Android reported video dimensions, an audio track and an advancing playback clock on this TV. It does not guarantee audible dialogue, subtitle rendering or completion.
- Both entries expire after seven days. The app reads 12 cards per page and performs no background streaming scans. Native Archive playback can populate this list without an imported catalog. Publisher embeds stay in the publisher player.

Run the offline checks with `sh native-player/checks/check.sh`. For a live audit, run `sh native-player/checks/audit.sh discovery-local` from the repository root. This sends title and year queries to Internet Archive. The input is a private `Binge-Watch.csv` with Title, Type, Year, Evidence, Search terms tested and IMDb ID columns. The audit makes bounded requests for up to two public candidates per title and checks S01E01 for series. Large audits can take a while and use considerable bandwidth. Keep generated files local. Review the resulting Playback.html or Playback.csv before transferring the index.

```sh
adb push discovery-local/checked.jsonl /sdcard/Android/data/dev.shiva.player/files/Movies/checked.jsonl
```

A missing match, unsupported codec, network error or incomplete sample leaves the title out of the imported shelf. Matching uses filenames and dates. It cannot establish the identity of mislabeled uploads. Search still includes discovery results and publisher videos.

## Episode coverage audit

After the initial audit, run `sh native-player/checks/expand.sh discovery-local` from the project root. The script writes to a new directory and prints the path. It reads the existing title list and recent checked files, searches for season collections and alternate listings, and probes candidates inside a limited Docker container. This can take hours and transfer several gigabytes. It does not change TV files.

The report uses regular episodes from Cinemeta. Money Heist uses [TVmaze](https://www.tvmaze.com/shows/27436) broadcast numbering. An unavailable guide, a different release order or a mislabeled upload can leave gaps. Specials and known future air dates are excluded. Coverage is by episode number, regardless of audio language. The duration check where metadata exists permits typical feature cuts and double-length TV premieres. A short episode, director’s cut or alternate edit may be withheld.

Review Series.html, Seasons.csv, Episode-checks.csv and Playback.html in the new directory. The first three report episode coverage and gaps. Playback includes unverified titles as well as sample results. Only checked.jsonl goes into the TV’s app-specific Movies directory. Results expire after seven days. No content is bundled with the APK.
