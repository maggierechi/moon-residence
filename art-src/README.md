# Art sources

Everything in `MoonResidenceUnity/Assets/MoonResidence/Art` is produced by the scripts here. You only need these scripts to change the models. Opening the Unity project does not need them.

Requirements: Blender 4.x and Python 3 with `numpy` and `Pillow` (Blender's own Python needs `numpy` too).

```bash
python3 art-src/fetch_assets.py art-src/downloads
```

```bash
python3 art-src/gen_textures.py
```

```bash
for a in pod rover girl site iss extras; do MR_SOURCES=art-src/downloads blender -b --factory-startup -P art-src/blender/$a.py; done
```

```bash
python3 art-src/build_textures.py
```

| Script | Makes |
|---|---|
| `fetch_assets.py` | Downloads the Poly Haven models and textures (CC0) and the NASA maps (public domain) into `art-src/downloads` (not committed) |
| `gen_textures.py` | Textures drawn in code: the Moon-phases poster, the US flag, the Apollo 11 plaque, gold foil, boot prints, tyre weave, and a Moon relief map from NASA elevation data |
| `blender/pod.py` | `Pod.fbx`: the round home (living room, kitchen, bed, grow shelf, airlock), with named empties for the keys, helmet, door, lights and walk spots |
| `blender/rover.py` | `Rover.fbx`: a rover inspired by the Apollo Lunar Roving Vehicle, with steering pivots and wheels |
| `blender/girl.py` | `Girl.fbx`: the rigged resident with the Idle, Walk, Sit, Drive, Grab, PutOnHelmet and Wave animations |
| `blender/site.py` | `ApolloSite.fbx`: Tranquility Base (Eagle's descent stage, plaque, flag, experiments, footprints, rope) |
| `blender/iss.py` | `ISS.fbx`: the International Space Station (truss, modules, Cupola, docked Soyuz and Progress), with solar arrays on pivots that turn to the Sun, and empties for the girl, the Cupola and the views |
| `blender/extras.py` | `Rocks.fbx` (simplified scans) and the star, Moon and Earth textures (`earth_4k.jpg` is NASA's Blue Marble with clouds, public domain, from NASA SVS 3615) |
| `build_textures.py` | Resizes the textures and packs the URP mask maps, then writes the `*.unity.json` material lists that Unity's setup reads |

Add `-- --render <folder>` after a Blender script to also render preview images.
