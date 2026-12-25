using System.Collections.Generic;
using UnityEngine;

namespace MoonResidence
{
    /// <summary>
    /// The resident's rover, inspired by the Apollo Lunar Roving Vehicle: four-wheel steering, soft suspension,
    /// and one-sixth gravity, so it floats over crests. No physics engine: the terrain height is sampled
    /// under each wheel every frame, which keeps it smooth and predictable on phones.
    /// </summary>
    public class Rover : MonoBehaviour
    {
        public float maxSpeed = 7.5f, reverseSpeed = 2.5f, accel = 2.6f, brake = 6f, coast = 0.8f;
        public float maxSteer = 26f, steerRate = 2.8f;
        public const float Gravity = 1.62f;

        public MoonTerrain Terrain;
        public List<MoonTerrain.Obstacle> Obstacles = new List<MoonTerrain.Obstacle>();
        public Vector2 Input;           // x steer, y throttle (-1..1)
        public bool Autopilot;
        public Vector3 AutopilotTarget;
        public bool Frozen;

        public float Speed { get; private set; }
        public Transform Seat { get; private set; }

        class Wheel
        {
            public Transform steer, spin;
            public Vector3 rest;                 // rest position in the rover's local space
            public Quaternion steerRest, spinRest;
            public Vector3 steerAxis, spinAxis;  // in their parents' local space
            public bool front;
            public float angle, offset;
        }

        readonly List<Wheel> wheels = new List<Wheel>();
        float wheelRadius = 0.41f, wheelbase = 2.3f, track = 1.8f;
        float yaw, steer, y, vy, pitch, roll, vPitch, vRoll;
        ParticleSystem dust;

        public static Rover Spawn(MoonAssets a, Vector3 pos, float yawDeg, MoonTerrain terrain)
        {
            var model = Instantiate(a.rover);
            model.name = "Rover model";
            model.transform.SetPositionAndRotation(Vector3.zero, Quaternion.identity);
            var front = Find.Child(model.transform, "ANCHOR_front");
            var rig = Rig.Wrap(model, front ? front.position : Vector3.forward, "Rover");
            var rover = rig.gameObject.AddComponent<Rover>();
            rover.Terrain = terrain;
            rover.Seat = Find.Child(model.transform, "ANCHOR_seat_driver");
            rover.FindWheels(model.transform);
            rover.MakeDust(a.dust);
            rover.yaw = yawDeg;
            rover.y = terrain ? terrain.HeightAt(pos) : pos.y;
            rig.position = new Vector3(pos.x, rover.y, pos.z);
            rig.rotation = Quaternion.Euler(0f, yawDeg, 0f);
            return rover;
        }

        void FindWheels(Transform model)
        {
            float minZ = 0f, maxZ = 0f, minX = 0f, maxX = 0f;
            foreach (var name in new[] { "FL", "FR", "RL", "RR" })
            {
                var s = Find.Child(model, "Steer_" + name);
                var w = Find.Child(model, "Wheel_" + name);
                if (s == null || w == null) continue;
                var wh = new Wheel
                {
                    steer = s, spin = w,
                    rest = transform.InverseTransformPoint(s.position),
                    steerRest = s.localRotation, spinRest = w.localRotation,
                    steerAxis = s.parent.InverseTransformDirection(transform.up).normalized,
                    spinAxis = w.parent.InverseTransformDirection(transform.right).normalized,
                };
                wh.front = wh.rest.z > 0f;
                wheels.Add(wh);
                minZ = Mathf.Min(minZ, wh.rest.z); maxZ = Mathf.Max(maxZ, wh.rest.z);
                minX = Mathf.Min(minX, wh.rest.x); maxX = Mathf.Max(maxX, wh.rest.x);
                wheelRadius = Mathf.Max(0.2f, wh.rest.y);
            }
            if (wheels.Count == 4)
            {
                wheelbase = maxZ - minZ;
                track = maxX - minX;
            }
            else Debug.LogWarning("Moon Residence: rover wheels not found (Steer_*/Wheel_* empties).");
        }

        void MakeDust(Material mat)
        {
            var go = new GameObject("Dust");
            go.transform.SetParent(transform, false);
            go.transform.localPosition = new Vector3(0f, 0.15f, -wheelbase * 0.5f - 0.2f);
            dust = go.AddComponent<ParticleSystem>();
            var main = dust.main;
            main.startLifetime = new ParticleSystem.MinMaxCurve(0.9f, 1.6f);
            main.startSpeed = new ParticleSystem.MinMaxCurve(1.2f, 2.6f);
            main.startSize = new ParticleSystem.MinMaxCurve(0.25f, 0.6f);
            main.startColor = new Color(0.55f, 0.53f, 0.5f, 0.55f);
            main.gravityModifier = Gravity / 9.81f;              // no air: dust flies in clean arcs and drops
            main.simulationSpace = ParticleSystemSimulationSpace.World;
            main.maxParticles = 400;
            var shape = dust.shape;
            shape.shapeType = ParticleSystemShapeType.Cone;
            shape.angle = 22f;
            shape.radius = 0.6f;
            go.transform.localRotation = Quaternion.Euler(-35f, 180f, 0f);  // up and backwards
            var emission = dust.emission;
            emission.rateOverTime = 0f;
            var col = dust.colorOverLifetime;
            col.enabled = true;
            var g = new Gradient();
            g.SetKeys(new[] { new GradientColorKey(Color.white, 0f), new GradientColorKey(Color.white, 1f) },
                      new[] { new GradientAlphaKey(0.6f, 0f), new GradientAlphaKey(0f, 1f) });
            col.color = g;
            var size = dust.sizeOverLifetime;
            size.enabled = true;
            size.size = new ParticleSystem.MinMaxCurve(1f, AnimationCurve.Linear(0f, 0.6f, 1f, 1.8f));
            var r = go.GetComponent<ParticleSystemRenderer>();
            r.sharedMaterial = mat;
            r.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off;
            dust.Play();
        }

        public void Place(Vector3 pos, float yawDeg)
        {
            yaw = yawDeg;
            y = Terrain ? Terrain.HeightAt(pos) : pos.y;
            vy = 0f;
            Speed = 0f;
            transform.SetPositionAndRotation(new Vector3(pos.x, y, pos.z), Quaternion.Euler(0f, yaw, 0f));
        }

        void Update()
        {
            float dt = Mathf.Min(Time.deltaTime, 0.05f);
            Vector2 input = Frozen ? Vector2.zero : Input;
            if (Autopilot && !Frozen) input = AutopilotInput();

            // --- speed
            float target = input.y >= 0f ? input.y * maxSpeed : input.y * reverseSpeed;
            float rate = Mathf.Abs(input.y) < 0.05f ? coast : (Mathf.Sign(target - Speed) != Mathf.Sign(Speed) && Mathf.Abs(Speed) > 0.2f ? brake : accel);
            Speed = Mathf.MoveTowards(Speed, target, rate * dt);

            // --- steering (front wheels one way, rear the other, like the LRV); gentler at speed
            float steerLimit = Mathf.Lerp(maxSteer, maxSteer * 0.45f, Mathf.Abs(Speed) / maxSpeed);
            steer = Mathf.MoveTowards(steer, input.x * steerLimit, steerRate * maxSteer * dt);
            float yawRate = Speed * Mathf.Tan(steer * Mathf.Deg2Rad) / (wheelbase * 0.5f) * Mathf.Rad2Deg;
            yaw += yawRate * dt;

            // --- move, then resolve boulders and the edge of the map
            var fwd = Damp.FromYaw(yaw);
            var pos = transform.position + fwd * (Speed * dt);
            pos = Collide(pos);

            // --- suspension: sample the ground under each wheel
            var rot = Quaternion.Euler(0f, yaw, 0f);
            float hFL = 0f, hFR = 0f, hRL = 0f, hRR = 0f, sum = 0f;
            foreach (var w in wheels)
            {
                var wp = pos + rot * new Vector3(w.rest.x, 0f, w.rest.z);
                float g = Terrain ? Terrain.HeightAt(wp) : 0f;
                sum += g;
                bool left = w.rest.x < 0f;
                if (w.front) { if (left) hFL = g; else hFR = g; }
                else { if (left) hRL = g; else hRR = g; }
            }
            float ground = wheels.Count > 0 ? sum / wheels.Count : (Terrain ? Terrain.HeightAt(pos) : 0f);
            float wantPitch = -Mathf.Atan2((hFL + hFR) - (hRL + hRR), 2f * wheelbase) * Mathf.Rad2Deg;
            float wantRoll = -Mathf.Atan2((hFL + hRL) - (hFR + hRR), 2f * track) * Mathf.Rad2Deg;   // +roll lifts the right side

            bool airborne = y > ground + 0.05f && vy > -0.5f;
            if (y > ground + 0.02f)
            {
                vy -= Gravity * dt;                               // floating in low gravity
            }
            else
            {
                float k = 70f, c = 11f;
                vy += (k * (ground - y) - c * vy) * dt;
                if (y < ground - 0.25f) { y = ground - 0.25f; vy = Mathf.Max(vy, 0f); }
            }
            y += vy * dt;
            // keep the body from sinking below the terrain when cresting quickly
            if (y < ground - 0.3f) y = ground - 0.3f;
            pos.y = y;

            float pk = airborne ? 4f : 45f, pc = airborne ? 2f : 9f;
            vPitch += (pk * Mathf.DeltaAngle(pitch, wantPitch) - pc * vPitch) * dt;
            vRoll += (pk * Mathf.DeltaAngle(roll, wantRoll) - pc * vRoll) * dt;
            pitch += vPitch * dt;
            roll += vRoll * dt;
            // lean a little toward the outside of turns
            float lean = yawRate * Speed * 0.012f;
            transform.SetPositionAndRotation(pos, Quaternion.Euler(pitch, yaw, roll + Mathf.Clamp(lean, -4f, 4f)));

            // --- wheels: spin, steer, and follow the ground individually
            float spinDeg = Speed * dt / wheelRadius * Mathf.Rad2Deg;
            foreach (var w in wheels)
            {
                w.angle += spinDeg;
                float sa = w.front ? steer : -steer;
                w.steer.localRotation = w.steerRest * Quaternion.AngleAxis(sa, w.steerAxis);
                w.spin.localRotation = w.spinRest * Quaternion.AngleAxis(w.angle, w.spinAxis);
                var wp = transform.TransformPoint(w.rest);
                float g = Terrain ? Terrain.HeightAt(wp) : 0f;
                float want = Mathf.Clamp(g + wheelRadius - wp.y, -0.18f, 0.18f);
                w.offset = Mathf.Lerp(w.offset, want, Damp.K(18f, dt));
                w.steer.position = transform.TransformPoint(w.rest) + transform.up * w.offset;
            }

            if (dust)
            {
                var e = dust.emission;
                e.rateOverTime = Mathf.Abs(Speed) > 1f && !airborne ? Mathf.Abs(Speed) * 9f : 0f;
            }
        }

        Vector3 Collide(Vector3 pos)
        {
            const float body = 1.5f;
            var p = new Vector2(pos.x, pos.z);
            foreach (var o in Obstacles)
            {
                var d = p - o.c;
                float min = o.r + body;
                if (d.sqrMagnitude < min * min && d.sqrMagnitude > 1e-6f)
                {
                    p = o.c + d.normalized * min;
                    Speed *= 0.4f;                                 // bump
                }
            }
            if (Terrain)
            {
                p.x = Mathf.Clamp(p.x, MoonTerrain.MinX + 8f, MoonTerrain.MinX + MoonTerrain.Size - 8f);
                p.y = Mathf.Clamp(p.y, MoonTerrain.MinZ + 8f, MoonTerrain.MinZ + MoonTerrain.Size - 8f);
            }
            return new Vector3(p.x, pos.y, p.y);
        }

        Vector2 AutopilotInput()
        {
            var to = Damp.Flat(AutopilotTarget - transform.position);
            float dist = to.magnitude;
            float want = Damp.Yaw(to);
            // look ahead for boulders and steer around them
            var fwd = Damp.FromYaw(yaw);
            var p = new Vector2(transform.position.x, transform.position.z);
            float avoid = 0f;
            foreach (var o in Obstacles)
            {
                var rel = o.c - p;
                float ahead = Vector2.Dot(rel, new Vector2(fwd.x, fwd.z));
                if (ahead < 0f || ahead > 18f) continue;
                float side = rel.x * fwd.z - rel.y * fwd.x;    // > 0: obstacle on the right
                float clear = o.r + 2.4f;
                if (Mathf.Abs(side) < clear) avoid += (side > 0f ? -1f : 1f) * (1f - ahead / 18f) * 1.5f;
            }
            float err = Mathf.DeltaAngle(yaw, want);
            float s = Mathf.Clamp(err / 25f + avoid, -1f, 1f);
            float throttle = Mathf.Clamp01(dist / 25f) * (Mathf.Abs(err) > 60f ? 0.4f : 0.9f);
            return new Vector2(s, throttle);
        }
    }
}
