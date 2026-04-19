# Video-stream-dead bug report

**Device**: Pixel 9 Pro (42170DLJG002CA) on Android 15 (Pixel-9-pro build).
**Glasses**: Ray-Ban Meta, BLE MAC `CC:68:02:C0:85:BA`, BT Classic MAC ends `72:bd`.
**App**: `com.bariendo.woundvision` (DAT camera-access sample modified), DAT SDK v0.6.0.

## Symptom
UI shows "reconnect glasses" / no video. DAT `StreamSession` created without error, no
exception from the SDK. But the video pipe never produces frames. Persistent across app
restarts and glasses removal-and-redon.

## Key log evidence (captured at ~17:38–17:41 local)

1. **WARP MediaQualityMonitor** sustained zero-throughput video:
   ```
   XMS:WARPStreamClientService: streamId: 117, streamType: VideoReceiver,
   recv bitrate: 0, recv fps: 0, dec fps: 0, dec key frames: 0
   ```
   Repeats every 5s for minutes.

2. **WARP LinkQualityMonitor** reports starved link:
   ```
   Link stats: rtt = 0 ms. Received 0.10 kbps, pkts 41. Sent 0.14 kbps, pkts 29.
   ```

3. **BLE ACL to glasses drops mid-session and doesn't recover**:
   ```
   [ACDC]…ACTION_ACL_DISCONNECTED - Device=DX01Z4:CC:68:02:C0:85:BA (LE)
   [ACDC]DeviceConnectivityStateMachine: BLE state changed CONNECTED → DISCONNECTED
   ```
   Preceded by UNCERTAIN_CONNECTION → CONNECTED a few seconds earlier, so link is
   flapping.

4. **BT Classic link stays in sniff mode**, A2DP never actually starts:
   ```
   bluetooth-a2dp: bta_av_do_start: A2dp stream start peer:…72:bd
     sco_occupied:false av_role:0x0 started:false wait:0x0
   ```
   Repeats every 5-6s. `spec_name:sniff_capable` on every PM check.

5. **App-side log is clean** — `StreamSession` starts, no DAT SDK errors, no
   callbacks from `videoStream` ever fire. Voice recognizer runs fine alongside.

6. **One suspicious early-session error** (may or may not be related):
   ```
   ActivityThread: Service com.meta.wearable.acdc.sdk.service.ACDCRegistrationService
   has leaked ServiceConnection
   BinderClient$getService$2$2$serviceConnection$1
   ```
   Comes from `ACDCSecureRegistrarDelegate$registerLinkableApp`. Fires when the
   Activity finishes before ACDC finishes binding.

## Files in this dir

- `full-<stamp>.log` — raw `adb logcat -d -t 20000` (all processes)
- `bt-stream-<stamp>.log` — filtered to glasses MACs / WARP / ACDC / a2dp / SCO
- `app-pid-<stamp>.log` — only our app pid (StreamViewModel + VoiceController view)

## Questions for the DAT team

1. Is the BLE ACL_DISCONNECTED on `CC:68:02:C0:85:BA` expected while a DAT video
   session is active? The control channel dropping mid-stream looks suspicious.
2. The WARP VideoReceiver stays alive reporting zero bitrate/fps/keyframes.
   Is there a way from the DAT SDK to force a keyframe request or re-negotiate,
   or is that internal to Meta Companion?
3. Does BT Classic sniff mode normally kill stream throughput? Should the host
   app pin the link to active during streaming, and if so how?
4. The `ACDCRegistrationService has leaked ServiceConnection` warning — is that
   benign, or does it indicate ACDC registration never completed for our app?
5. Known RF interference thresholds that produce this exact "stream alive, 0
   frames" state (2.4GHz wifi, other BT devices, USB3)?
