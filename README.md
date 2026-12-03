# BlackBox Telemetry App

An Android app that turns a phone into a black box for the car. It reads the motion sensors and GPS while you drive, detects hard braking, sharp acceleration and turns, and saves the whole trip as a CSV file you can share.

<p>
  <img src="docs/blackbox-idle.jpg" alt="Home screen before a trip" width="260">
  <img src="docs/blackbox-rec.jpg" alt="Live recording with speed, longitudinal acceleration and yaw" width="260">
  <img src="docs/blackbox-share.jpg" alt="Trip summary with the CSV file ready to share" width="260">
</p>

Case study: [alessandrocaldara.ch/projects/blackbox.html](https://alessandrocaldara.ch/projects/blackbox.html)

## What it does

- **Live dashboard** during a trip: speed (km/h), longitudinal acceleration (m/s²) and yaw rate (rad/s), with a recording indicator.
- **Event detection** with thresholds and a persistence time, so a single noisy reading does not trigger an event:

  | Event | Condition | Held for |
  |---|---|---|
  | `BRAKE` | longitudinal acceleration ≤ −3.0 m/s² | 300 ms |
  | `ACCEL` | longitudinal acceleration ≥ 2.0 m/s² | 300 ms |
  | `TURN_Gauche` / `TURN_Droite` (left / right) | yaw rate ≥ 0.5 rad/s | 300 ms |

- **Trip summary**: top speed, 0-100 km/h and 100-0 km/h times, distance travelled.
- **CSV export**: one file per trip (`blackbox_yyyyMMdd_HHmmss.csv`), shared through the Android share sheet with a `FileProvider`.

## How it works

- **GPS**: `FusedLocationProviderClient` with high accuracy, updates every 500 ms (250 ms at the fastest). Speed and distance come from the location fixes.
- **Motion**: `TYPE_LINEAR_ACCELERATION` when the phone has it; otherwise the raw accelerometer with a low-pass filter (α = 0.9) to remove gravity. The phone's X axis is read as the car's forward axis and the gyroscope's Z axis as yaw. Sensors run at `SENSOR_DELAY_GAME`.
- **Logging**: each GPS fix is written with its coordinates, a coroutine adds a sample every 200 ms (without coordinates), and every detected event gets its own row.
- **UI**: a single screen in Jetpack Compose with Material 3. The interface is in French.

CSV format (`g_long` is in g, `yaw` in rad/s):

```
timestamp,lat,lon,speed_kmh,g_long,yaw,distance_m,event
```

## Stack

Kotlin · Jetpack Compose · Material 3 · Android sensors (accelerometer, gyroscope) · Google Play Services Location · Kotlin coroutines

## Run it

1. Open the project in Android Studio (JDK 17).
2. Run it on a real phone. The emulator has no real motion sensors or GPS.
3. Allow location access, tap start, and drive (as a passenger, or with the phone fixed in a holder).

Requires Android 7.0 (API 24) or newer.

## Context

Individual project for the Séminaire de programmation, University of Geneva, 2025.
I built it at the start of the second year of my bachelor's degree.

Honest limits: the thresholds are fixed values and the axes assume the phone is held in one fixed position in the car. They are not calibrated per vehicle or per phone orientation.

## Author

Alessandro Caldara · [alessandrocaldara.ch](https://alessandrocaldara.ch)

## License

All rights reserved. This code is shared for viewing only: it may not be used, copied, modified or distributed without my written permission. See [LICENSE](LICENSE).
