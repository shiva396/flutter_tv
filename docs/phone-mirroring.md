# Phone mirroring proposal

The first target is a Realme 13 Pro+ sending to the Sonivision hi352l. Keep Android and iPhone on the same pairing protocol and TV receiver. The current Flutter TV Cast screen launches third-party receivers. The design below is a proposed next milestone.

## Pairing on the local network

1. On the TV, select **Cast screen → Pair a phone**. Show a QR code only while this page is open. Include the local endpoint, an ephemeral key fingerprint and a high-entropy one-time pairing secret. Expire unused codes quickly.
2. In the phone companion app, scan the QR code. Connect directly to the TV over the local network and verify its key. This avoids depending on multicast discovery. Both devices need a route to each other. Guest Wi-Fi may isolate clients.
3. Show the same short verification code on both screens. Require approval on the TV and the phone’s screen-sharing consent. Support one sender at a time. Never start sharing from a cold launch.
4. Both ends have a visible Stop action. Stop capture and free network and decoder resources on disconnect, timeout or TV Home. Keep the launcher usable after a failed connection.

## Implementation choices to validate

- Use Flutter for shared pairing, device status and playback controls. Keep screen capture and accelerated video paths native.
- Android sender first. Use [MediaProjection](https://developer.android.com/media/grow/media-projection) and a visible media-projection foreground service with fresh system consent for each session. Respect app and system capture restrictions.
- iPhone sender next. Use the [Apple screen sharing APIs](https://developer.apple.com/documentation/screencapturekit) available on the target iOS release and evaluate [ReplayKit](https://developer.apple.com/documentation/replaykit) for older versions. Full Xcode, signing and a physical iPhone are required to validate this path.
- Start with an encrypted WebRTC video track on the LAN. Do not rely on external signaling or relay servers. Verify a maintained ARMv7 build and hardware decode on the TV before adding the dependency to the launcher. Keep a separate receiver process or app if it materially affects idle launcher memory.
- Start at 480p, 15 fps, video only. Measure CPU, PSS, decoder drops and input-to-display delay, then try 720p. Add audio only after checking platform capture rules and device performance.

## First acceptance test

Send a moving test pattern, then a user-approved phone screen. Test portrait and landscape, a rejected connection, an expired QR code, returning Home and stopping from the phone. Verify no additional stream continues after Stop. Repeat on both platforms before claiming cross-platform support.

A companion app can support ordinary screen sharing without being a certified Google Cast or AirPlay receiver. It cannot guarantee every phone model, protected media or native Cast menus in third-party apps.
