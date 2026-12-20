# itel ISW-O11 Companion (Android)

Clean-room Android companion app for the itel ISW-O11 smartwatch (Native Storm),
development started from static REA of the FitCloudPro companion APK
(`com.topstep.fitcloudpro` 2.6.6). Android only — no iPhone target.

## Status

Scaffold + verified debug build. The app's own framing/transport is implemented
and unit-tested; the concrete TopStep GATT profile (service/characteristic
UUIDs, auth/bind handshake, real wire format) is **not yet known** and must be
confirmed with a physical ISW-O11 + Android phone (phase 0, see below).
Nothing in `:protocol` should be sent to a real watch until that mapping exists.

## Modules

- `:protocol` — pure Kotlin/JVM: connection-state enum, CRC-16/MODBUS, frame
  codec + streaming parser, command types (ours, provisional), BLE transport
  interface. Unit-tested off-device with recorded-style fixtures.
- `:app` — Android app (Jetpack Compose): GATT transport skeleton behind
  `BleTransport`, `DeviceManager`, foreground service (`connectedDevice`),
  `CompanionDeviceService` for system-initiated wakeups, notification-listener
  forwarding, Health Connect writes with dedup `clientRecordId`s, DataStore.

## REA facts this design is based on (FitCloudPro 2.6.6, static only)

- 21,053 classes, 92 manifest components, minSdk 21 / targetSdk 36.
- `DeviceService` (foreground `connectedDevice`) + `SportService`,
  `NaviService`, `MyNotificationListenerService`.
- DeviceManager role is obfuscated class `qb.z0` (tag "DeviceManager"):
  StateFlows for device info (`Sa.a`: id?, name, boolean) and connection
  state enum `Sa.b` = NO_DEVICE, BT_DISABLED, DISCONNECTED, PRE_CONNECTING,
  CONNECTING, CONNECTED. `saveDevice` persists the bound device locally.
- Candidate vendor UUID strings exist (suffix `-3c17-d293-8e48-14fe2e4da212`)
  but are NOT yet attributed to the watch vs. the RealSil audio SDK.
- `assets/ble_analyze.js` is a NetEase Cloud Music IoT script: the watch sends
  a command code, phone-side JS fetches data, result goes back to the watch.
  That pattern is the intended template for added features.

Full investigation notes live outside this repo (local REA evidence).

## Build

```bash
./gradlew :protocol:test :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

CI (GitHub Actions, public repo = free standard runners): every push/PR runs
`:protocol:test` + `assembleDebug` on `ubuntu-latest` and uploads the debug APK
as a 14-day artifact.

## Roadmap

- [ ] Phase 0 (needs hardware): discover the O11's real GATT profile
      (nRF Connect), capture FitCloudPro <-> watch traffic (HCI snoop),
      trace `qb.z0` connect/auth paths, fill `BleConfig`, map real commands.
- [ ] Phase 1: scan/connect/auth/reconnect, time sync, battery read.
- [ ] Phase 2: health sync (steps, HR, SpO2, sleep, sport) -> Health Connect.
- [ ] Phase 3: notification push, DND, reminders, find phone/watch.
- [ ] Phase 4: added features (health export to own backend/CSV/MQTT,
      custom notification/automation bridge).

## Notes

- Package/signing are our own (`id.o11.companion`); this project does not
  modify or redistribute FitCloudPro code or assets. REA output stays local.
- During development the release build is debug-signed; wire a real
  keystore from CI secrets before publishing.
