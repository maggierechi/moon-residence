using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Rendering;

namespace MoonResidence
{
    /// <summary>
    /// The World scene: your pod, the plain outside it and Tranquility Base, all in one place.
    /// Pod: grab the keys, put the helmet on, go through the airlock.
    /// Drive: steer the rover across the mare (or let the autopilot do it).
    /// Museum: walk along the rope around the Apollo 11 site and tap the glowing markers.
    /// </summary>
    public class WorldDirector : MonoBehaviour
    {
        public static readonly Vector3 SitePosition = new Vector3(150f, 0f, 430f);
        const float ArriveRadius = 46f, RopeWalkRadius = 19.6f, SeatDrop = 0.8f;

        enum PodStep { Keys, Helmet, Door, Leaving }

        MoonAssets a;
        Camera cam;
        CameraRig rig;
        Hud hud;
        Volume post;
        MoonTerrain terrain;
        Rover rover;
        Avatar girl;

        // pod
        Transform pod, podKeys, podHelmet, door, marker;
        Vector3 podCentre, keysStand, helmetStand, doorStand, doorOpen, outside;
        float podRadius = 4f, wallHeight = 2.5f, domeRise = 1.45f, floorY;
        PodStep step;
        readonly Dictionary<Collider, PodStep> podTaps = new Dictionary<Collider, PodStep>();
        bool busy;

        // site
        Transform site;
        Vector3 siteCentre, visitorSpot;
        readonly Dictionary<Collider, ExhibitInfo> exhibitTaps = new Dictionary<Collider, ExhibitInfo>();
        readonly Dictionary<ExhibitInfo, Vector3> exhibitPos = new Dictionary<ExhibitInfo, Vector3>();
        readonly HashSet<string> discovered = new HashSet<string>();
        readonly List<GameObject> markers = new List<GameObject>();
        Vector3 museumFocus;

        void Start()
        {
            a = MoonAssets.Load();
            hud = Game.I.Hud;
            hud.ClearAll();

            cam = Look.MakeCamera(0.05f, 4000f, 58f);
            rig = cam.gameObject.AddComponent<CameraRig>();
            Look.Sky(a ? a.skybox : null);
            // morning at Tranquility Base: the Sun is low in the east, Earth hangs high in the west
            Look.MakeSun(new Vector3(0.92f, 0.3f, 0.22f), 4.0f, new Color(1f, 0.97f, 0.93f));
            post = Look.PostFx();
            var earthDir = new Vector3(-0.39f, 0.9f, 0.18f).normalized;
            var earth = Look.Sphere("Earth", a ? a.earth : null, 34f, 96, 48);
            earth.transform.position = earthDir * 2100f;
            earth.transform.rotation = Quaternion.Euler(0f, 200f, 23f);
            earth.GetComponent<MeshRenderer>().shadowCastingMode = ShadowCastingMode.Off;

            BuildPod();
            terrain = MoonTerrain.Build(a, new Vector2(podCentre.x, podCentre.z), new Vector2(SitePosition.x, SitePosition.z));
            BuildSite();
            BuildRover();
            // outdoor reflections: one over the whole plain, a sharper one at Tranquility Base
            Look.Probe("Plain reflections", new Vector3(podCentre.x + 8f, 2.5f, podCentre.z + 8f), new Vector3(1200f, 400f, 1200f), 1, 64);
            Look.Probe("Site reflections", siteCentre + Vector3.up * 2.5f, new Vector3(90f, 40f, 90f), 2);

            girl = Avatar.Spawn(a.girl, Find.Pos(pod, "ANCHOR_spawn", podCentre + Vector3.right), 0f);
            girl.transform.rotation = Quaternion.LookRotation(Damp.Flat(podCentre - girl.transform.position).normalized + Vector3.forward * 0.001f);
            girl.Ground = _ => floorY;

            EnterPod();
        }

        // ------------------------------------------------------------------ building

        void BuildPod()
        {
            pod = Instantiate(a.pod).transform;
            pod.name = "Pod";
            pod.position = Vector3.zero;
            var pivot = Find.Pos(pod, "ANCHOR_cam_pivot", new Vector3(0f, 1.25f, 0f));
            podCentre = new Vector3(pivot.x, 0f, pivot.z);
            floorY = pod.position.y;

            podKeys = Find.Child(pod, "Keys");
            podHelmet = Find.Child(pod, "Helmet");
            door = Find.Child(pod, "Door");
            keysStand = Find.Pos(pod, "ANCHOR_keys_stand", podCentre);
            helmetStand = Find.Pos(pod, "ANCHOR_helmet_stand", podCentre);
            doorStand = Find.Pos(pod, "ANCHOR_door_stand", podCentre);
            doorOpen = Find.Pos(pod, "ANCHOR_door_open", door ? door.position : podCentre);
            outside = Find.Pos(pod, "ANCHOR_outside", podCentre + Vector3.forward * 7f);

            AddTap(podKeys, PodStep.Keys);
            AddTap(podHelmet, PodStep.Helmet);
            AddTap(door, PodStep.Door);

            // warm interior lighting at the empties the model provides
            AddLight("LIGHT_ceiling", 5.5f, 8f, new Color(1f, 0.9f, 0.78f), true);
            for (int i = 0; i < 4; i++) AddLight("LIGHT_cove" + i, 1.8f, 4.5f, new Color(1f, 0.85f, 0.68f), false);
            AddLight("LIGHT_grow", 1.4f, 2.6f, new Color(1f, 0.45f, 0.85f), false);
            AddLight("LIGHT_porch", 3f, 9f, new Color(1f, 0.9f, 0.75f), false);

            var probe = Look.Probe("Pod reflections", pivot, new Vector3(podRadius * 2f, 4.2f, podRadius * 2f), 3);
            probe.boxProjection = true;
            probe.intensity = 0.8f;
            probe.farClipPlane = 30f;

            marker = Look.Marker("Hint marker", a.marker, 0.07f).transform;
            Destroy(marker.GetComponent<Collider>());
        }

        void AddLight(string anchor, float intensity, float range, Color color, bool shadows)
        {
            var t = Find.Child(pod, anchor);
            if (t == null) return;
            var l = new GameObject(anchor).AddComponent<Light>();
            l.transform.position = t.position;
            l.type = LightType.Point;
            l.intensity = intensity;
            l.range = range;
            l.color = color;
            l.shadows = shadows ? LightShadows.Soft : LightShadows.None;
            l.shadowBias = 0.02f;
        }

        /// <summary>A generous invisible box around an object, so it's easy to tap with a finger.</summary>
        void AddTap(Transform t, PodStep s)
        {
            if (t == null) return;
            var rs = t.GetComponentsInChildren<Renderer>();
            if (rs.Length == 0) return;
            var b = rs[0].bounds;
            foreach (var r in rs) b.Encapsulate(r.bounds);
            var go = new GameObject("Tap " + t.name);
            go.transform.SetParent(t, true);
            go.transform.position = b.center;
            var box = go.AddComponent<BoxCollider>();
            box.size = Vector3.Max(b.size * 1.5f, Vector3.one * 0.45f);
            podTaps[box] = s;
        }

        void BuildSite()
        {
            site = Instantiate(a.apolloSite).transform;
            site.name = "Tranquility Base";
            site.position = SitePosition;
            var centre = Find.Pos(site, "ANCHOR_site_center", SitePosition);
            var visitor = Find.Pos(site, "ANCHOR_visitor", SitePosition + Vector3.back * 19f);
            // turn the site so the visitor spot faces the road from home
            float from = Damp.Yaw(Damp.Flat(visitor - centre)), to = Damp.Yaw(Damp.Flat(podCentre - centre));
            site.RotateAround(centre, Vector3.up, Mathf.DeltaAngle(from, to));
            siteCentre = Find.Pos(site, "ANCHOR_site_center", SitePosition);
            visitorSpot = Find.Pos(site, "ANCHOR_visitor", visitor);
            museumFocus = siteCentre + Vector3.up * 2f;

            foreach (var e in Exhibits.All)
            {
                var t = Find.Child(site, "ANCHOR_exhibit_" + e.Id);
                if (t == null) continue;
                exhibitPos[e] = t.position;
                var m = Look.Marker("Exhibit " + e.Id, a.marker, 0.6f);
                m.transform.position = t.position + Vector3.up * 0.9f;
                exhibitTaps[m.GetComponent<Collider>()] = e;
                m.SetActive(false);
                markers.Add(m);
            }
        }

        void BuildRover()
        {
            var radial = Damp.Flat(outside - podCentre).normalized;
            if (radial.sqrMagnitude < 0.1f) radial = Vector3.forward;
            var tangent = Vector3.Cross(Vector3.up, radial);
            var spot = outside + radial * 4.2f + tangent * 1.2f;
            rover = Rover.Spawn(a, spot, Damp.Yaw(Damp.Flat(siteCentre - spot)), terrain);
            rover.Obstacles.AddRange(terrain.Obstacles);
            rover.Obstacles.Add(new MoonTerrain.Obstacle { c = new Vector2(podCentre.x, podCentre.z), r = podRadius + 1.2f });
            rover.Obstacles.Add(new MoonTerrain.Obstacle { c = new Vector2(siteCentre.x, siteCentre.z), r = 18.5f });
            rover.AutopilotTarget = siteCentre + Damp.Flat(visitorSpot - siteCentre).normalized * 26f;
            rover.Frozen = true;
        }

        // ------------------------------------------------------------------ pod

        void EnterPod()
        {
            Game.I.Stage = Stage.Pod;
            Look.Ambient(new Color(0.3f, 0.28f, 0.26f));
            Look.SetExposure(post, 0.35f);
            rig.Focus = () => girl.transform.position + Vector3.up * 1.0f;
            rig.Constrain = InsidePod;
            rig.Follow = null;
            rig.minDistance = 0.9f; rig.maxDistance = 3.2f; rig.minPitch = -15f; rig.maxPitch = 60f;
            rig.Set(Damp.Yaw(Damp.Flat(girl.transform.position - podCentre)) + 25f, 12f, 2.6f);
            rig.Snap();
            step = PodStep.Keys;
            ShowPodStep();
        }

        /// <summary>Keep the camera inside the pod: under the dome, off the walls and above the floor.</summary>
        Vector3 InsidePod(Vector3 focus, Vector3 want)
        {
            if (Damp.Flat(focus - podCentre).magnitude > podRadius - 0.3f) return want;    // leaving: let it go
            bool Ok(Vector3 p)
            {
                float r = Damp.Flat(p - podCentre).magnitude;
                if (r > podRadius - 0.35f) return false;
                float q = Mathf.Clamp01(r / podRadius);
                float ceiling = floorY + wallHeight + domeRise * Mathf.Sqrt(1f - q * q) - 0.3f;
                return p.y > floorY + 0.25f && p.y < ceiling;
            }
            if (Ok(want)) return want;
            float lo = 0f, hi = 1f;
            for (int i = 0; i < 12; i++)
            {
                float mid = (lo + hi) * 0.5f;
                if (Ok(Vector3.Lerp(focus, want, mid))) lo = mid; else hi = mid;
            }
            return Vector3.Lerp(focus, want, lo);
        }

        void ShowPodStep()
        {
            Transform target = null;
            switch (step)
            {
                case PodStep.Keys:
                    hud.Hint("Welcome home! Let's go for a drive. First, grab your rover keys from the hook.");
                    hud.Actions(new[] { new Hud.Action("Grab the keys", () => DoPodStep(PodStep.Keys), true) });
                    target = podKeys;
                    break;
                case PodStep.Helmet:
                    hud.Hint("Don't forget your helmet! There's no air outside.");
                    hud.Actions(new[] { new Hud.Action("Put on the helmet", () => DoPodStep(PodStep.Helmet), true) });
                    target = podHelmet;
                    break;
                case PodStep.Door:
                    hud.Hint("Suited up. The rover is parked outside the airlock.");
                    hud.Actions(new[] { new Hud.Action("Open the airlock", () => DoPodStep(PodStep.Door), true) });
                    target = door;
                    break;
                default:
                    hud.Hint(null);
                    hud.Actions(null);
                    break;
            }
            marker.gameObject.SetActive(target != null);
            if (target != null)
            {
                var rs = target.GetComponentsInChildren<Renderer>();
                var top = target.position;
                if (rs.Length > 0) { var b = rs[0].bounds; foreach (var r in rs) b.Encapsulate(r.bounds); top = b.center + Vector3.up * (b.extents.y + 0.18f); }
                marker.position = top;
            }
        }

        void DoPodStep(PodStep s)
        {
            if (busy || s != step) return;
            busy = true;
            hud.Actions(null);
            marker.gameObject.SetActive(false);
            switch (s)
            {
                case PodStep.Keys:
                    hud.Hint("Walking to the key hook…");
                    girl.WalkPath(PodPath(girl.transform.position, keysStand), () => StartCoroutine(GrabKeys()), podKeys ? podKeys.position : (Vector3?)null);
                    break;
                case PodStep.Helmet:
                    hud.Hint("Helmet time…");
                    girl.WalkPath(PodPath(girl.transform.position, helmetStand), () => StartCoroutine(PutOnHelmet()), podHelmet ? podHelmet.position : (Vector3?)null);
                    break;
                case PodStep.Door:
                    hud.Hint("Cycling the airlock…");
                    girl.WalkPath(PodPath(girl.transform.position, doorStand), () => StartCoroutine(GoOutside()), door ? door.position : (Vector3?)null);
                    break;
            }
        }

        IEnumerator GrabKeys()
        {
            StartCoroutine(girl.Do("Grab"));
            yield return new WaitForSeconds(0.55f);
            if (podKeys) podKeys.gameObject.SetActive(false);
            girl.Suit(false, true);
            yield return new WaitForSeconds(girl.Length("Grab") - 0.5f);
            step = PodStep.Helmet;
            busy = false;
            ShowPodStep();
        }

        IEnumerator PutOnHelmet()
        {
            StartCoroutine(girl.Do("PutOnHelmet"));
            yield return new WaitForSeconds(0.9f);
            if (podHelmet) podHelmet.gameObject.SetActive(false);
            girl.Suit(true, true);
            yield return new WaitForSeconds(girl.Length("PutOnHelmet") - 0.85f);
            step = PodStep.Door;
            busy = false;
            ShowPodStep();
        }

        IEnumerator GoOutside()
        {
            step = PodStep.Leaving;
            ShowPodStep();
            if (door)
            {
                var closed = door.position;
                var open = new Vector3(doorOpen.x, closed.y, doorOpen.z);
                for (float t = 0; t < 1f; t += Time.deltaTime / 1.1f)
                {
                    door.position = Vector3.Lerp(closed, open, Mathf.SmoothStep(0f, 1f, t));
                    yield return null;
                }
            }
            var doorway = door ? new Vector3(door.position.x, floorY, door.position.z) : outside;
            var threshold = door ? Damp.Flat(doorway - podCentre).normalized : Vector3.zero;
            doorway = podCentre + threshold * (podRadius - 0.1f);
            bool walked = false;
            girl.WalkPath(new[] { doorway, outside }, () => walked = true);
            float timeout = 8f;
            while (!walked && timeout > 0f) { timeout -= Time.deltaTime; yield return null; }
            busy = false;
            Game.I.Go(Stage.Drive, EnterDrive);
        }

        /// <summary>Paths inside the round pod: along the wall if both ends are near it, otherwise via the open middle.</summary>
        List<Vector3> PodPath(Vector3 from, Vector3 to)
        {
            var path = new List<Vector3>();
            var a0 = Damp.Flat(from - podCentre);
            var a1 = Damp.Flat(to - podCentre);
            float r0 = a0.magnitude, r1 = a1.magnitude;
            float t0 = Mathf.Atan2(a0.z, a0.x) * Mathf.Rad2Deg, t1 = Mathf.Atan2(a1.z, a1.x) * Mathf.Rad2Deg;
            float dt = Mathf.DeltaAngle(t0, t1);
            if (Vector3.Distance(from, to) < 1.2f) { path.Add(to); return path; }
            float r = r0 > 2.4f && r1 > 2.4f && Mathf.Abs(dt) < 70f ? Mathf.Min(r0, r1) : 1.2f;
            int n = Mathf.Max(1, Mathf.CeilToInt(Mathf.Abs(dt) / 12f));
            for (int i = 0; i <= n; i++)
            {
                float th = (t0 + dt * i / n) * Mathf.Deg2Rad;
                path.Add(podCentre + new Vector3(Mathf.Cos(th), 0f, Mathf.Sin(th)) * r);
            }
            path.Add(to);
            return path;
        }

        // ------------------------------------------------------------------ drive

        void EnterDrive()
        {
            Game.I.Stage = Stage.Drive;
            Look.Ambient(new Color(0.07f, 0.07f, 0.08f));
            Look.SetExposure(post, 0.2f);
            marker.gameObject.SetActive(false);

            girl.Stop();
            girl.Suit(true, false);
            girl.transform.rotation = rover.transform.rotation;
            var seat = rover.Seat ? rover.Seat : rover.transform;
            girl.transform.position = seat.position - rover.transform.up * SeatDrop;
            girl.transform.SetParent(seat, true);
            girl.Play("Drive", 0f);

            rover.Frozen = false;
            rover.Autopilot = false;
            rig.Focus = () => rover.transform.position + Vector3.up * 1.4f;
            rig.Constrain = AboveGround;
            rig.Follow = () => rover.transform.eulerAngles.y;
            rig.minDistance = 4f; rig.maxDistance = 16f; rig.minPitch = 2f; rig.maxPitch = 55f;
            rig.Set(rover.transform.eulerAngles.y, 14f, 7.5f);
            rig.Snap();

            hud.Hint(null);
            hud.Actions(null);
            hud.Drive(true, () => rover.Autopilot = !rover.Autopilot, Park);
        }

        Vector3 AboveGround(Vector3 focus, Vector3 want)
        {
            float g = terrain.HeightAt(want) + 0.9f;
            if (want.y < g) want.y = g;
            return want;
        }

        void Update()
        {
            if (Game.I.Switching) return;
            switch (Game.I.Stage)
            {
                case Stage.Pod: UpdatePod(); break;
                case Stage.Drive: UpdateDrive(); break;
                case Stage.Museum: UpdateMuseum(); break;
            }
        }

        void UpdatePod()
        {
            var t = Game.I.Touch;
            if (!t.Tapped || busy) return;
            if (Physics.Raycast(cam.ScreenPointToRay(t.TapPosition), out var hit, 20f) && podTaps.TryGetValue(hit.collider, out var s))
                DoPodStep(s);
        }

        void UpdateDrive()
        {
            var stick = hud.JoystickValue;
            float kx = Input.GetAxisRaw("Horizontal"), ky = Input.GetAxisRaw("Vertical");
            var input = new Vector2(Mathf.Abs(kx) > Mathf.Abs(stick.x) ? kx : stick.x, Mathf.Abs(ky) > Mathf.Abs(stick.y) ? ky : stick.y);
            if (input.sqrMagnitude > 0.04f) rover.Autopilot = false;
            rover.Input = input;
            float d = Damp.Flat(rover.transform.position - siteCentre).magnitude;
            bool arrived = d < ArriveRadius;
            hud.UpdateDrive(Mathf.Max(0f, d - ArriveRadius), Mathf.Abs(rover.Speed) * 3.6f, rover.Autopilot, arrived);
        }

        void Park()
        {
            rover.Frozen = true;
            rover.Autopilot = false;
            Game.I.Go(Stage.Museum, EnterMuseum);
        }

        // ------------------------------------------------------------------ museum

        void EnterMuseum()
        {
            Game.I.Stage = Stage.Museum;
            hud.Drive(false);
            girl.transform.SetParent(null, true);
            girl.Ground = p => terrain.HeightAt(p);
            girl.walkSpeed = 2.3f;                 // a bouncy lunar lope
            var spot = siteCentre + Damp.Flat(visitorSpot - siteCentre).normalized * RopeWalkRadius;
            spot.y = terrain.HeightAt(spot);
            girl.transform.SetPositionAndRotation(spot, Quaternion.LookRotation(Damp.Flat(siteCentre - spot).normalized));
            girl.Suit(true, false);
            StartCoroutine(girl.Do("Wave"));

            // park the rover beside her, facing the site
            var side = Vector3.Cross(Vector3.up, Damp.Flat(siteCentre - spot).normalized);
            var rp = spot + Damp.Flat(spot - siteCentre).normalized * 3.5f + side * 3.2f;
            rover.Place(rp, Damp.Yaw(Damp.Flat(siteCentre - rp)));

            foreach (var m in markers) m.SetActive(true);
            museumFocus = siteCentre + Vector3.up * 1.8f;
            rig.Focus = () => museumFocus;
            rig.Constrain = AboveGround;
            rig.Follow = null;
            rig.minDistance = 6f; rig.maxDistance = 42f; rig.minPitch = 3f; rig.maxPitch = 70f;
            rig.Set(Damp.Yaw(Damp.Flat(siteCentre - spot)) + 20f, 20f, 26f);
            rig.Snap();
            hud.Hint("Tranquility Base: the first footprints on another world. Tap a glowing marker to learn its story.");
            hud.Museum(true, () => Game.I.Go(Stage.Globe));
            hud.UpdateMuseum(discovered.Count, exhibitTaps.Count);
        }

        void UpdateMuseum()
        {
            var t = Game.I.Touch;
            if (!t.Tapped || hud.InfoOpen) return;
            if (Physics.Raycast(cam.ScreenPointToRay(t.TapPosition), out var hit, 200f) && exhibitTaps.TryGetValue(hit.collider, out var e))
                OpenExhibit(e);
        }

        void OpenExhibit(ExhibitInfo e)
        {
            discovered.Add(e.Id);
            hud.UpdateMuseum(discovered.Count, exhibitTaps.Count);
            hud.Hint(null);
            var p = exhibitPos[e];
            StartCoroutine(MoveFocus(p + Vector3.up * 0.8f, Mathf.Min(rig.distance, 9f)));
            // she walks around the rope to the point closest to the exhibit
            girl.WalkPath(RopeArc(girl.transform.position, p), null, p);
            hud.Info(e, () =>
            {
                hud.Info(null, null);
                StartCoroutine(MoveFocus(siteCentre + Vector3.up * 1.8f, Mathf.Max(rig.distance, 22f)));
            });
        }

        IEnumerator MoveFocus(Vector3 to, float dist)
        {
            var from = museumFocus;
            float d0 = rig.distance;
            for (float t = 0; t < 1f; t += Time.deltaTime / 0.9f)
            {
                float e = Mathf.SmoothStep(0f, 1f, t);
                museumFocus = Vector3.Lerp(from, to, e);
                rig.distance = Mathf.Lerp(d0, dist, e);
                yield return null;
            }
            museumFocus = to;
        }

        List<Vector3> RopeArc(Vector3 from, Vector3 exhibit)
        {
            var a0 = Damp.Flat(from - siteCentre);
            var a1 = Damp.Flat(exhibit - siteCentre);
            if (a1.sqrMagnitude < 0.01f) a1 = a0;
            float t0 = Mathf.Atan2(a0.z, a0.x) * Mathf.Rad2Deg, t1 = Mathf.Atan2(a1.z, a1.x) * Mathf.Rad2Deg;
            float dt = Mathf.DeltaAngle(t0, t1);
            var path = new List<Vector3>();
            int n = Mathf.Max(1, Mathf.CeilToInt(Mathf.Abs(dt) / 8f));
            for (int i = 1; i <= n; i++)
            {
                float th = (t0 + dt * i / n) * Mathf.Deg2Rad;
                path.Add(siteCentre + new Vector3(Mathf.Cos(th), 0f, Mathf.Sin(th)) * RopeWalkRadius);
            }
            return path;
        }
    }
}
