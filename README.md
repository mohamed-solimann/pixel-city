# Pixel City

A top-down pixel-art city for Android: walk around, get into a car, drive it,
and watch the traffic keep itself in order.

Native rewrite of the earlier HTML prototype, built so it can grow: new
vehicles, districts and missions are new files in one package, not a rewrite.

## Stack

- Kotlin, LibGDX 1.12.1 (no Unity, no engine editor needed)
- Gradle, three modules: `core` (all game logic, platform independent),
  `android` (the APK), `desktop` (fast local testing and video capture)
- Landscape only, minSdk 24, targetSdk 34

## Project layout

```
core/src/main/kotlin/com/msse/pixelcity/
  GameConfig.kt          tuning values (tile size, city size, speeds)
  PixelCityGame.kt       LibGDX Game entry point
  assets/Atlas.kt        loads atlas.png + atlas.json into named sprites
  world/CityMap.kt       tile grid, props, building collision
  world/CityGenerator.kt builds the city from a fixed seed
  world/Signals.kt       traffic light cycle per intersection
  world/TrafficSystem.kt AI cars: lanes, lights, follow distance, no overlap
  entities/              Car, Dir, Player
  render/                world drawing, camera, HUD, UI shapes, frame capture
  input/                 touch/keyboard controls, scripted demo driver
  screens/GameScreen.kt  the game loop
assets/                  atlas.png + atlas.json (32 px pixel art)
android/                 Android launcher, manifest (landscape), icon
desktop/                 desktop launcher
```

## Art

All art is one sprite sheet, `assets/atlas.png`, with a name table in
`assets/atlas.json` (`{"tile":32,"rects":{"car_red":[846,1,24,44], ...}}`).
To add art: draw it into the sheet, add a rectangle to the json, then draw it by
name. No code changes needed for a new sprite.

## Build

Requires JDK 17 and an Android SDK with platform 34 and build-tools 34.0.0.
Point `local.properties` at the SDK (`sdk.dir=/path/to/android-sdk`) or set
`ANDROID_HOME`.

```bash
./gradlew :android:assembleDebug        # APK -> android/build/outputs/apk/debug/
./gradlew :desktop:run                  # play it on the desktop
./gradlew :desktop:run --args="--demo"  # scripted play (walk, drive, exit)
```

To capture screenshots and a clip without a recorder:

```bash
PIXELCITY_CAPTURE=/tmp/frames ./gradlew :desktop:run --args="--demo"
ffmpeg -framerate 10 -i /tmp/frames/frame-%04d.png -vf vflip -c:v libx264 -pix_fmt yuv420p out.mp4
```

Frames come out of GL upside down, hence `vflip`.

## Controls

- Drag anywhere on the left: floating joystick, walks the player, steers the car.
- Bottom-right button: get into the nearest car / get out.
- Tap a car you are standing next to: also gets in.
- Desktop: WASD or arrows to move, E or Space to get in and out.

## Traffic rules

Cars drive lane to lane between intersections. Before moving, a car checks the
light, whether the intersection it is entering is already occupied, the gap to
the car in front, and finally whether the next step would overlap any other
body. A move that would overlap is never applied, so cars cannot pass through
each other. Cars the player leaves are snapped back onto the nearest lane.

## Pedestrians and collisions

`world/PedestrianSystem.kt` walks people around the pavement rings; they only step onto a crossing when the cars on that road have a red light. Every tree, pole, bench, bin and hydrant has a collision box (`CityMap.solids`), so the player is blocked by all of them. A car move that would overlap another car is a crash: both stop, the impact is marked, and the camera shakes if you were driving.
