# Moon Residence (Unity)

The Unity version of the prototype, with realistic 3D:

1. **The Moon** turns in space, built from NASA's real colour and elevation maps. Earth hangs in the distance. Drag to spin it, pinch to zoom, then tap it (or **Go home**) to dive down to your pod.
2. **Your pod**, seen from inside. The camera follows the girl around the room and never leaves the walls. She walks to the hook and **grabs the keys**, **puts her helmet on**, and goes out through the **airlock**.
3. **The drive.** You steer the rover with the thumb stick across craters and boulders. It floats over crests in the low gravity and kicks up dust. **Autopilot** drives for you.
4. **Tranquility Base.** Park at the rope around the Apollo 11 landing site. Tap a glowing marker and she walks around the rope to it while its story opens: Eagle, the plaque, the flag, the laser reflector, the seismometer, the first footprints, the memorial items, and why the site is protected.

All the 3D models were made for this project in Blender (see `../art-src`). The furniture, plants, rocks and textures come from Poly Haven (CC0, free for any use), and the Moon, Earth and star maps come from NASA (public domain). No paid assets were used.

## Open it on your Mac (once)

1. Install **Unity Hub** from <https://unity.com/download> and sign in. The free Personal licence is enough.
2. In Unity Hub, open **Installs**, click **Install Editor** and pick **Unity 6.3 LTS** (6000.3.x). Newer 6.x versions work too. When it asks for modules, tick **iOS Build Support**. Tick **Android Build Support** too if you want Android.
3. In Unity Hub, open **Projects**, click **Add**, choose **Add project from disk**, and select this `MoonResidenceUnity` folder.
4. Open the project. **The first time takes a while** (about 5 to 15 minutes) while Unity imports everything. A **"Moon Residence"** progress bar then sets the project up by itself: render settings, materials, scenes and app settings.
5. When the Globe scene is open, press **▶ Play** at the top of the window.

Trying it on the computer:

| Action | Mouse and keyboard |
|---|---|
| Look around | drag with the left button |
| Zoom | mouse wheel |
| Tap | click |
| Drive the rover | the on-screen stick, or W A S D / arrow keys |

If anything looks wrong after an update, run **Moon Residence → Set Up Project** from the top menu. It's safe to repeat. **Moon Residence → Open World Scene** starts directly in the pod.

## Put it on your iPhone

1. In Unity: **File → Build Profiles** (on older versions, **Build Settings**), choose **iOS**, then **Switch Platform**.
2. Click **Build**, then make and choose a new folder such as `Builds/iOS`. Unity writes an Xcode project there.
3. Open `Unity-iPhone.xcodeproj` from that folder in Xcode. Select the **Unity-iPhone** target, open **Signing & Capabilities** and pick your **Team** (your Apple ID).
4. Plug in your iPhone, choose it at the top of Xcode, and press **Run**. The first time, your iPhone may ask you to trust the developer: open **Settings → General → VPN & Device Management**.

## How the project is organised

| Path | What's there |
|---|---|
| `Assets/MoonResidence/Art/Models` | The FBX models (Pod, Rover, Girl, ApolloSite, Rocks) and their material lists (`*.unity.json`) |
| `Assets/MoonResidence/Art/Textures` | Textures, already resized and packed for phones |
| `Assets/MoonResidence/Editor/MoonSetup.cs` | The one-click project setup |
| `Assets/MoonResidence/Scripts/Core` | Start-up and scene changes (`Game`), touch input, sky/light/post-processing helpers |
| `Assets/MoonResidence/Scripts/Globe` | The opening Moon screen |
| `Assets/MoonResidence/Scripts/World` | The pod, the girl, the camera, the terrain, the rover, the museum and the exhibit texts |
| `Assets/MoonResidence/Scripts/UI` | The on-screen interface (UI Toolkit) and the thumb stick |
| `Assets/MoonResidence/Resources` | Interface style (`MoonUI.uss`) |

The scenes build themselves from code when they start, so the two scene files only contain a "director" object.
