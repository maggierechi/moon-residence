# Moon Residence

> **New: the Unity version** lives in [`MoonResidenceUnity/`](MoonResidenceUnity/README.md), with realistic 3D, an inside-the-pod camera and smooth rover driving. Its models are made by the scripts in [`art-src/`](art-src/README.md). See [`PLAN.md`](PLAN.md) for where the project is heading. The Kotlin Multiplatform prototype described below stays here for reference.

A first playable prototype of Moon Residence: your home on the Moon.

1. **The Moon.** The app opens on a 3D Moon, with its seas in roughly the right places. Spin it with your finger, then tap it (or **Go home**) to fly down to your pod in the Sea of Tranquility.
2. **Your pod.** A small round home with a living room, a kitchen and a bed, seen from above like a dollhouse. Drag to look around and pinch to zoom. Grab the **rover keys** by the door, put on your **helmet**, then head out through the **airlock**.
3. **The drive.** Steer the rover with the joystick (or turn on **Autopilot**) across the Moon to the Apollo 11 landing site. A light beam marks it. Low gravity makes the rover hop over crater rims and kick up dust.
4. **Tranquility Base.** Park and walk up to the museum rope. Drag to orbit the site and tap the glowing dots to learn about each object: Eagle's descent stage, the plaque, the flag, the laser reflector, the moonquake detector, the first footprints, the memorial items, and why the site is protected.

Everything runs from one Kotlin codebase on **Android** and **iOS** (plus a desktop window for quick testing).

## How it's built

- **Kotlin Multiplatform + Compose Multiplatform**: shared UI and logic in `shared/src/commonMain`.
- **A small 3D engine written in shared Kotlin** (`shared/src/commonMain/kotlin/com/moonresidence/engine`). Compose has no 3D, so the engine handles transforms, lighting, near-plane clipping and back-to-front sorting itself, then draws every triangle in one batched `drawVertices` call. Scenes stay at a few thousand triangles; preparing a frame takes about 1 ms on a laptop.
- **All 3D models are built in code** from simple shapes (boxes, cylinders, spheres), in a low-poly style. There are no 3D asset files.

| Folder | What's there |
|---|---|
| `shared/.../engine` | Math, meshes and shape builders, scene graph, cameras, renderer, `SceneView` composable |
| `shared/.../avatar` | The resident: blonde ponytail, white suit with lavender trim, helmet, walk and sit animations |
| `shared/.../models` | Rover, pod exterior, Earth, rocks, Apollo 11 hardware |
| `shared/.../world` | The terrain between the pod and Tranquility Base (craters, rocks, level ground at both ends) |
| `shared/.../scenes` | `MoonGlobeScene`, `PodScene`, `SurfaceScene` (driving and museum) |
| `shared/.../content` | Exhibit texts |
| `shared/.../ui` | Overlays: hints, buttons, joystick, info cards |
| `androidApp/` | Android entry point |
| `iosApp/` | Xcode project for iOS |
| `desktopApp/` | Desktop window for testing on a computer |

## Running it

**Android.** Open the project in Android Studio and run the `androidApp` configuration, or from a terminal:

```bash
./gradlew :androidApp:installDebug
```

**iOS.** You need a Mac with Xcode. Open `iosApp/iosApp.xcodeproj`, pick a simulator or your iPhone, and press Run. To run on a real iPhone, set your team in `iosApp/Configuration/Config.xcconfig` (`TEAM_ID=`).

**Desktop (for quick testing).** Arrow keys or WASD drive the rover:

```bash
./gradlew :desktopApp:run
```

**Tests.**

```bash
./gradlew :shared:jvmTest
```

## Notes

- Apollo 11 had no rover; the first Moon rover flew on Apollo 15. The rover here is the resident's own.
- The flag is shown standing, as it was photographed in 1969. Its info card explains that the liftoff blast probably knocked it over.
- Distances are squeezed so the drive takes about half a minute.
- Hardware-accelerated `drawVertices` needs Android 10 or newer. On older Android versions the app falls back to drawing triangles one by one, which is slower.
