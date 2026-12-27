using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;

namespace MoonResidence
{
    /// <summary>
    /// A spacewalk at the International Space Station. The station flies where it really is right now
    /// (IssTracker), with Earth turning below, the Sun where it really is, orbital night in Earth's shadow,
    /// and solar arrays that turn to face the Sun.
    ///
    /// Two views:
    ///   Ride along        the camera travels with the station (drag to look around, pinch to zoom out
    ///                     from the girl to the whole station). Earth slides by underneath.
    ///   Watch from space  the camera stays still in space, far away, and you see the station circle Earth.
    ///
    /// Scale: the station is in metres. Earth would be thousands of kilometres away, too far for the GPU's
    /// precision, so it is drawn 1000 times smaller and 1000 times closer, always in the same direction
    /// from the camera: it looks exactly the same.
    /// </summary>
    public class OrbitDirector : MonoBehaviour
    {
        const int EarthLayer = 4;                     // a built-in layer, used only so each sun can light its own things
        const float EarthScale = 0.001f;              // Earth is drawn in kilometres, the station in metres
        const float FarStars = 50000f;

        IssTracker iss;
        Camera cam;
        CameraRig rig;
        Transform station, earth, stars, girl, marker, limb;
        Light sunStation, sunEarth;
        LineRenderer tether, orbitRing;
        Mesh limbMesh;
        Vector3 girlAnchor, cupola, girlStart;
        readonly List<(Transform pivot, Quaternion start)> arrays = new List<(Transform, Quaternion)>();
        Quaternion starsStart = Quaternion.identity;
        float oldShadowDistance = -1f;

        bool fromSpace, intro = true, eclipse;
        float spaceYaw = -30f, spacePitch = 20f, spaceDistance = 24000f;
        float hudTimer;

        void Start()
        {
            var a = MoonAssets.Load();
            Game.I.Stage = Stage.Orbit;
            iss = gameObject.AddComponent<IssTracker>();
            StartCoroutine(IssLive.Refresh());

            cam = Look.MakeCamera(0.1f, FarStars * 1.2f, 50f);
            cam.clearFlags = CameraClearFlags.SolidColor;
            cam.backgroundColor = Color.black;
            Look.Sky(a ? a.skybox : null);             // still used for reflections on the metal
            Look.Ambient(new Color(0.03f, 0.035f, 0.045f));
            Look.PostFx(0.55f, 0.2f, 0f);
            if (GraphicsSettings.currentRenderPipeline is UniversalRenderPipelineAsset urp)
            {
                oldShadowDistance = urp.shadowDistance;
                urp.shadowDistance = 320f;
            }

            // two suns in the same direction: one lights the station (and goes out in Earth's shadow), one lights Earth
            sunStation = Look.MakeSun(Vector3.up, 2.6f, new Color(1f, 0.98f, 0.95f));
            sunStation.cullingMask = ~(1 << EarthLayer);
            sunEarth = Look.MakeSun(Vector3.up, 2.2f, new Color(1f, 0.98f, 0.95f));
            sunEarth.name = "Sun (Earth)";
            sunEarth.shadows = LightShadows.None;
            sunEarth.cullingMask = 1 << EarthLayer;
            RenderSettings.sun = sunStation;

            stars = Look.Sphere("Stars", a ? a.starSphere : null, FarStars, 64, 32).transform;
            Quiet(stars.gameObject);
            starsStart = Quaternion.Euler(0f, 0f, 63f);   // tilt the Milky Way across the view

            earth = Look.Sphere("Earth", a ? a.earthOrbit : null, IssTracker.EarthRadiusKm, 256, 128).transform;
            Quiet(earth.gameObject);
            earth.gameObject.layer = EarthLayer;
            limb = MakeLimb(a ? a.atmosphere : null);

            BuildStation(a);
            BuildGirl(a);

            marker = Look.Marker("ISS marker", a ? a.marker : null, 1f).transform;
            marker.localScale = Vector3.one * 90f;
            marker.gameObject.layer = EarthLayer;
            marker.gameObject.SetActive(false);
            orbitRing = MakeLine("Orbit path", a ? a.marker : null, 18f, 181);
            orbitRing.gameObject.SetActive(false);

            rig = cam.gameObject.AddComponent<CameraRig>();
            rig.minDistance = 2.5f; rig.maxDistance = 260f; rig.minPitch = -80f; rig.maxPitch = 80f;
            rig.dragSpeed = 260f; rig.smooth = 6f;
            rig.Focus = () => Vector3.Lerp(girl ? girl.position + Vector3.up * 1.0f : girlAnchor, Vector3.zero,
                                           Mathf.InverseLerp(10f, 120f, rig.distance));
            rig.Set(-150f, 12f, 240f);
            rig.Snap();

            Game.I.Hud.ClearAll();
            StartCoroutine(Arrive());
        }

        void OnDestroy()
        {
            if (oldShadowDistance >= 0f && GraphicsSettings.currentRenderPipeline is UniversalRenderPipelineAsset urp)
                urp.shadowDistance = oldShadowDistance;
        }

        static void Quiet(GameObject go)
        {
            var r = go.GetComponent<MeshRenderer>();
            r.shadowCastingMode = ShadowCastingMode.Off;
            r.receiveShadows = false;
            r.lightProbeUsage = LightProbeUsage.Off;
            r.reflectionProbeUsage = ReflectionProbeUsage.Off;
        }

        // ------------------------------------------------------------------ building

        void BuildStation(MoonAssets a)
        {
            var root = new GameObject("ISS").transform;
            station = root;
            if (a == null || a.iss == null) { Debug.LogError("Moon Residence: ISS.fbx missing. Run Moon Residence > Set Up Project."); return; }
            var model = Instantiate(a.iss);
            model.name = "ISS model";
            model.transform.SetPositionAndRotation(Vector3.zero, Quaternion.identity);
            // turn the model so its direction of flight is +Z and its top (away from Earth) is +Y
            var o = model.transform.position;
            var front = Find.Pos(model.transform, "ANCHOR_front", o + Vector3.forward) - o;
            var up = Find.Pos(model.transform, "ANCHOR_zenith", o + Vector3.up) - o;
            var r = Quaternion.LookRotation(front, up);
            model.transform.rotation = Quaternion.Inverse(r) * model.transform.rotation;
            model.transform.SetParent(root, true);

            girlAnchor = Find.Pos(model.transform, "ANCHOR_girl", new Vector3(-9f, -6f, -6f));
            cupola = Find.Pos(model.transform, "ANCHOR_cupola", new Vector3(-6f, -4f, -8f));
            foreach (var p in Find.StartingWith(model.transform, "SolarPivot_")) arrays.Add((p, p.rotation));
            foreach (var mr in model.GetComponentsInChildren<MeshRenderer>())
            {
                mr.shadowCastingMode = ShadowCastingMode.On;
                mr.receiveShadows = true;
            }
            var probe = Look.Probe("Station reflections", Vector3.zero, new Vector3(260f, 160f, 220f), 1, 128);
            probe.farClipPlane = 1000f;
        }

        void BuildGirl(MoonAssets a)
        {
            if (a == null || a.girl == null) return;
            var av = Avatar.Spawn(a.girl, girlAnchor, -20f);
            av.Suit(true, false);
            av.Play("Idle");
            girl = av.transform;
            girlStart = girlAnchor;
            tether = MakeLine("Tether", null, 0.035f, 16);
            var m = new Material(Shader.Find("Universal Render Pipeline/Unlit")) { name = "Tether" };
            m.SetColor("_BaseColor", new Color(0.92f, 0.9f, 0.84f));
            tether.sharedMaterial = m;
            tether.gameObject.layer = 0;
            StartCoroutine(WaveSoon(av));
        }

        IEnumerator WaveSoon(Avatar av)
        {
            yield return new WaitForSeconds(4.2f);
            yield return av.Do("Wave");
        }

        LineRenderer MakeLine(string name, Material mat, float width, int points)
        {
            var go = new GameObject(name);
            go.layer = EarthLayer;
            var lr = go.AddComponent<LineRenderer>();
            lr.useWorldSpace = true;
            lr.positionCount = points;
            lr.widthMultiplier = width;
            lr.numCapVertices = 2;
            lr.shadowCastingMode = ShadowCastingMode.Off;
            lr.receiveShadows = false;
            if (mat != null) lr.sharedMaterial = mat;
            return lr;
        }

        /// <summary>The thin blue glow of the atmosphere along Earth's edge, as a ring that always faces the camera.</summary>
        Transform MakeLimb(Material mat)
        {
            var go = new GameObject("Atmosphere");
            go.layer = EarthLayer;
            limbMesh = new Mesh { name = "Limb" };
            limbMesh.MarkDynamic();
            go.AddComponent<MeshFilter>().sharedMesh = limbMesh;
            var r = go.AddComponent<MeshRenderer>();
            r.sharedMaterial = mat;
            r.shadowCastingMode = ShadowCastingMode.Off;
            r.receiveShadows = false;
            return go.transform;
        }

        static readonly float[] LimbRings = { -0.35f, 0f, 0.25f, 1f };          // angle offsets, in glow widths
        static readonly Color[] LimbColors =
        {
            new Color(0.25f, 0.45f, 1f, 0f), new Color(0.45f, 0.7f, 1f, 0.95f),
            new Color(0.3f, 0.55f, 1f, 0.55f), new Color(0.1f, 0.25f, 0.9f, 0f),
        };

        void UpdateLimb(Vector3 earthCentre, float radius)
        {
            var toEarth = earthCentre - cam.transform.position;
            float d = toEarth.magnitude;
            if (d <= radius * 1.0001f) return;
            float edge = Mathf.Asin(radius / d);                                  // angular radius of Earth's disc
            float glow = Mathf.Atan(radius * 0.016f / Mathf.Sqrt(d * d - radius * radius));  // ~100 km of air
            float dist = Mathf.Sqrt(d * d - radius * radius) * 0.85f;             // just in front of the edge
            const int seg = 160;
            var v = new Vector3[seg * LimbRings.Length];
            var c = new Color[v.Length];
            for (int k = 0; k < LimbRings.Length; k++)
            {
                float ang = edge + LimbRings[k] * glow * 2.5f;
                for (int i = 0; i < seg; i++)
                {
                    float phi = i * Mathf.PI * 2f / seg;
                    v[k * seg + i] = new Vector3(Mathf.Sin(ang) * Mathf.Cos(phi), Mathf.Sin(ang) * Mathf.Sin(phi), Mathf.Cos(ang)) * dist;
                    c[k * seg + i] = LimbColors[k];
                }
            }
            if (limbMesh.vertexCount != v.Length)
            {
                limbMesh.Clear();
                limbMesh.vertices = v;
                var tris = new List<int>();
                for (int k = 0; k + 1 < LimbRings.Length; k++)
                for (int i = 0; i < seg; i++)
                {
                    int a0 = k * seg + i, a1 = k * seg + (i + 1) % seg, b0 = a0 + seg, b1 = a1 + seg;
                    tris.AddRange(new[] { a0, b0, a1, a1, b0, b1 });
                }
                limbMesh.SetTriangles(tris, 0);
            }
            else limbMesh.vertices = v;
            limbMesh.colors = c;
            limbMesh.RecalculateBounds();
            limb.SetPositionAndRotation(cam.transform.position, Quaternion.LookRotation(toEarth, Vector3.up));
        }

        // ------------------------------------------------------------------ flow

        IEnumerator Arrive()
        {
            var hud = Game.I.Hud;
            hud.Hint("Welcome to the International Space Station! It circles Earth every 93 minutes, about 400 km up, " +
                     "and you are flying with it right now, over the place it really is.");
            float t = 0f;
            while (t < 1f && intro)                    // glide in from far away to the girl
            {
                t += Time.deltaTime / 5.5f;
                float e = Mathf.SmoothStep(0f, 1f, t);
                rig.distance = Mathf.Lerp(240f, 9f, e);
                rig.yaw = Mathf.Lerp(-150f, -200f, e);
                rig.pitch = Mathf.Lerp(12f, 8f, e);
                if (Game.I.Touch.Busy) break;
                yield return null;
            }
            intro = false;
            yield return new WaitForSeconds(3.5f);
            hud.Hint(null);
            ShowHud();
        }

        void ShowHud()
        {
            Game.I.Hud.Orbit(true, IssLive.Open, ToggleView, () => Game.I.Go(Stage.Globe));
            RefreshHud();
        }

        void ToggleView()
        {
            if (Game.I.Switching) return;
            StartCoroutine(Switch());
        }

        IEnumerator Switch()
        {
            var hud = Game.I.Hud;
            yield return hud.Fade(1f, 0.35f);
            fromSpace = !fromSpace;
            rig.enabled = !fromSpace;
            cam.nearClipPlane = fromSpace ? 20f : 0.1f;
            station.gameObject.SetActive(!fromSpace);
            if (girl) girl.gameObject.SetActive(!fromSpace);
            if (tether) tether.gameObject.SetActive(!fromSpace);
            marker.gameObject.SetActive(fromSpace);
            orbitRing.gameObject.SetActive(fromSpace);
            RefreshHud();
            yield return hud.Fade(0f, 0.45f);
        }

        void RefreshHud()
        {
            if (!Game.I.Hud.OrbitOpen) return;
            string stats = $"{iss.SpeedKmh:#,0} km/h · {iss.AltitudeKm:0} km up";
            stats += iss.Live ? " · live position" : " · simulated (offline)";
            if (eclipse) stats += "\nOrbital night: the station is in Earth's shadow";
            Game.I.Hud.UpdateOrbit(iss.Where(), stats, fromSpace);
        }

        // ------------------------------------------------------------------ every frame

        void LateUpdate()
        {
            if (station == null) return;
            // Earth's orientation: the point below the station is straight down, its track points forward
            var q = Quaternion.Inverse(Quaternion.LookRotation(iss.Heading(), iss.Down()));
            earth.rotation = q;
            float orbitR = IssTracker.EarthRadiusKm + iss.AltitudeKm;   // km
            // the stars stay put in space; seen from the station they turn once per orbit
            var inertial = Quaternion.AngleAxis(-(float)(iss.OrbitAngle % 360.0), Vector3.right);
            stars.rotation = inertial * starsStart;

            // the Sun
            var ss = IssTracker.Subsolar();
            var sunDir = q * Look.LatLon(ss.x, ss.y);
            var sunRot = Quaternion.LookRotation(-sunDir, Vector3.up);
            sunStation.transform.rotation = sunRot;
            sunEarth.transform.rotation = sunRot;
            float dUp = Vector3.Dot(sunDir, Vector3.up);
            float perp = orbitR * Mathf.Sqrt(Mathf.Max(0f, 1f - dUp * dUp));
            bool dark = dUp < 0f && perp < IssTracker.EarthRadiusKm;
            if (dark != eclipse) { eclipse = dark; RefreshHud(); }
            float fade = Mathf.Clamp01((perp - IssTracker.EarthRadiusKm) / 120f);   // a short sunset at the edge
            float lit = dUp >= 0f ? 1f : fade;
            sunStation.intensity = Mathf.Lerp(sunStation.intensity, 2.6f * lit, Damp.K(3f, Time.deltaTime));
            RenderSettings.ambientIntensity = 1f;

            // solar arrays track the Sun around the truss (the station's X axis)
            var s = sunDir;
            float alpha = Mathf.Atan2(-s.y, s.z) * Mathf.Rad2Deg;
            if (alpha > 90f) alpha -= 180f; else if (alpha < -90f) alpha += 180f;
            foreach (var (pivot, start) in arrays)
                pivot.rotation = Quaternion.AngleAxis(alpha, Vector3.right) * start;

            if (!fromSpace) RideAlong(orbitR);
            else FromSpace(orbitR, inertial);

            stars.position = cam.transform.position;

            if (girl)
            {
                // floating: a slow bob and turn on the end of her tether
                float t = Time.time;
                girl.position = girlStart + new Vector3(Mathf.Sin(t * 0.37f) * 0.25f, Mathf.Sin(t * 0.53f) * 0.18f, Mathf.Cos(t * 0.29f) * 0.22f);
                girl.rotation = Quaternion.Euler(Mathf.Sin(t * 0.21f) * 8f - 12f, -20f + Mathf.Sin(t * 0.13f) * 20f, Mathf.Sin(t * 0.17f) * 6f);
                if (tether && tether.gameObject.activeSelf)
                {
                    var p0 = girl.position + girl.up * 1.15f - girl.forward * 0.2f;
                    var p2 = cupola + (girlStart - cupola).normalized * 1.6f;
                    var mid = (p0 + p2) * 0.5f + new Vector3(0f, -0.6f, 0f) + Vector3.Cross(p2 - p0, Vector3.up).normalized * Mathf.Sin(t * 0.4f) * 0.3f;
                    for (int i = 0; i < tether.positionCount; i++)
                    {
                        float k = i / (tether.positionCount - 1f);
                        tether.SetPosition(i, (1 - k) * (1 - k) * p0 + 2 * (1 - k) * k * mid + k * k * p2);
                    }
                }
            }

            hudTimer += Time.deltaTime;
            if (hudTimer > 0.5f) { hudTimer = 0f; RefreshHud(); }
        }

        void RideAlong(float orbitR)
        {
            // Earth's centre in metres is (0, -orbitR km, 0); draw it 1000x smaller, same direction from the camera
            var camPos = cam.transform.position;
            var centreM = new Vector3(0f, -orbitR * 1000f, 0f);
            var centre = camPos + (centreM - camPos) * EarthScale;
            earth.position = centre;
            earth.localScale = Vector3.one * IssTracker.EarthRadiusKm;
            UpdateLimb(centre, IssTracker.EarthRadiusKm);
        }

        void FromSpace(float orbitR, Quaternion inertial)
        {
            // everything in kilometres here; the station is the glowing marker at the top of its orbit
            var input = Game.I.Touch;
            if (input.Drag != Vector2.zero)
            {
                spaceYaw -= input.Drag.x * 200f;
                spacePitch = Mathf.Clamp(spacePitch - input.Drag.y * 120f, -80f, 80f);
            }
            if (input.Pinch != 1f) spaceDistance = Mathf.Clamp(spaceDistance / input.Pinch, 11000f, 45000f);

            var centre = new Vector3(0f, -orbitR, 0f);
            earth.position = centre;
            earth.localScale = Vector3.one * IssTracker.EarthRadiusKm;
            marker.position = Vector3.zero;
            // the camera hangs still in space (the inertial frame), so the station visibly travels round
            var view = inertial * Quaternion.Euler(spacePitch, spaceYaw, 0f);
            cam.transform.position = centre - view * Vector3.forward * spaceDistance;
            cam.transform.rotation = Quaternion.LookRotation(centre - cam.transform.position, inertial * Vector3.up);
            for (int i = 0; i < orbitRing.positionCount; i++)
            {
                float a = i * Mathf.PI * 2f / (orbitRing.positionCount - 1);
                orbitRing.SetPosition(i, centre + new Vector3(0f, Mathf.Cos(a), Mathf.Sin(a)) * orbitR);
            }
            UpdateLimb(centre, IssTracker.EarthRadiusKm);
        }
    }
}
