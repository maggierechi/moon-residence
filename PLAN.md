# Moon Residence: plan

A chill home on the Moon, built around community and learning. You live in your own pod, drive out to real places such as the Apollo 11 site, and learn their stories. Later you visit friends, watch NASA films in the Moon cinema, and play mini games.

## Where we are

**v0.1, Kotlin Multiplatform prototype** (`shared/`, `androidApp/`, `iosApp/`). It proved the flow (Moon, pod, keys, helmet, rover, Apollo 11 site), but a hand-written 3D renderer on a Compose canvas can't get close to realistic, and the driving wasn't smooth. It stays in the repo for reference.

**v0.2, Unity prototype** (`MoonResidenceUnity/`, made from the scripts in `art-src/`). It plays the same flow with real 3D: lights, shadows, reflections, post-processing, and a rigged, animated avatar.

| Piece | State |
|---|---|
| Globe screen: NASA Moon maps, Earth, stars, pin on home, dive-in | done |
| Pod interior with an inside camera that stays within the walls | done |
| Keys, helmet and airlock sequence, with the girl walking and animating | done |
| Terrain: craters, boulders, horizon; flattened pads at home and at the site | done |
| Rover: four-wheel steering, soft suspension, low gravity, dust, autopilot | done |
| Tranquility Base museum: 8 exhibits with texts, markers, walking along the rope | done |
| One-click Unity setup (URP, materials, scenes, iOS/Android settings) | done; compile-checked, not yet run in the Unity editor |
| First run on your iPhone | next: needs the Mac (see `MoonResidenceUnity/README.md`) |

## Next steps, in order

1. **First run and tuning on the iPhone.** Check frame rate, then adjust light levels, camera feel, rover handling and text sizes on a real screen.
2. **Pod lighting bake.** Bake soft indirect light into the pod on the Mac (Unity's Lightmapper) for a more photographic interior at lower cost.
3. **Sound.** Ambient pod hum, rover motor, suit breathing, and a soft music bed, from free CC0 sources.
4. **Astronomy Picture of the Day.** A screen in the pod, using NASA's free APOD API (cache the image and text daily).
5. **Birthday sky.** Pick a date and see the APOD for your birthday in each year since 1995, as a timeline.
6. **More places.** Apollo 15's rover tracks and Hadley Rille, Apollo 17 and the Lunokhod rovers, shown with the same museum system.
7. **Your avatar.** Hair, skin and suit colours; then a simple editor.
8. **Residents** (needs a backend):
   - accounts and a neighbourhood of pods;
   - visiting a pod and sending gifts;
   - safety first: friends-only by default, preset messages before free chat, reporting and blocking, and age rules (COPPA, GDPR-K) if it's for kids.
9. **Moon cinema** (NASA public-domain videos) and a **bowling alley**.
10. **Arcade.** An original retro shoot-'em-up mini game with our own designs.

## Ideas to keep (not planned yet)

- **Live from the International Space Station.** Show the ISS as a small model circling Earth on the Globe screen. Tap it to watch live video from the station.
  - **Where it is:** free position APIs, such as Open Notify's `iss-now` and wheretheiss.at, give its current position, so it can be drawn in the right place above Earth.
  - **Live video:** NASA streams live views from the ISS on YouTube and NASA+. YouTube live video IDs change over time, so the link should come from a small config file we can update without an app release.
  - **Playing it:** Unity's video player can't play YouTube. Options are opening the stream in the YouTube app or browser (simplest), an in-app web view, or a direct video stream if NASA provides one.
  - **Fallback:** recorded NASA footage when the station is out of contact or the stream is down. Check NASA's media guidelines before shipping.

## Principles

- **Free, original art only.** Everything is either made by us in code or in Blender, or comes from CC0 and public-domain sources (Poly Haven, NASA). Every source is listed in `art-src/`.
- **Real facts.** Exhibit texts are checked against NASA sources. Protected sites stay behind the rope, as NASA's 2011 guidelines and the 2020 One Small Step Act ask.
- **Phone first.** Keep 60 fps on a recent iPhone. Scenes stay at a few hundred thousand triangles, with compressed textures and one shadowed light outdoors.
