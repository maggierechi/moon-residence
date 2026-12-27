using System.Collections;
using UnityEngine;

namespace MoonResidence
{
    /// <summary>
    /// The opening screen: the real Moon (NASA LRO colour map and LOLA relief) turning in space, Earth in the
    /// distance, and a glowing pin on your home in the Sea of Tranquility. Drag to spin, pinch to zoom,
    /// tap the Moon or "Go home" to dive in, or "Visit the ISS" to fly to the space station above Earth.
    /// </summary>
    public class GlobeDirector : MonoBehaviour
    {
        // Tranquility Base, where Apollo 11 landed and where our pod stands
        const float HomeLat = 0.674f, HomeLon = 23.473f;
        const float Radius = 1f;

        Camera cam;
        Transform moon, pin, earth;
        Quaternion spin;
        float distance = 3.4f, targetDistance = 3.4f;
        Vector2 velocity;
        bool diving;

        void Start()
        {
            var a = MoonAssets.Load();
            Game.I.Stage = Stage.Globe;
            cam = Look.MakeCamera(0.01f, 200f, 40f);
            Look.Sky(a ? a.skybox : null);
            Look.Ambient(new Color(0.015f, 0.015f, 0.02f));
            Look.MakeSun(new Vector3(-1f, 0.25f, -0.55f), 2.2f, new Color(1f, 0.97f, 0.92f));
            Look.PostFx(0.5f, 0.3f, 0.2f);

            moon = Look.Sphere("Moon", a ? a.moonGlobe : null, Radius, 192, 96).transform;
            moon.gameObject.AddComponent<SphereCollider>().radius = 1f;

            pin = Look.Marker("Home pin", a ? a.marker : null, 0.035f).transform;
            pin.SetParent(moon, false);
            pin.localPosition = Look.LatLon(HomeLat, HomeLon) * 1.005f;
            pin.localScale = Vector3.one * 0.0175f / Radius;

            earth = Look.Sphere("Earth", a ? a.earth : null, 0.9f, 96, 48).transform;
            earth.position = new Vector3(-9f, 3.5f, 28f);
            earth.rotation = Quaternion.Euler(-10f, 160f, 23f);

            // start with home a little to the left of centre so the first spin reveals it
            spin = Quaternion.Inverse(Quaternion.LookRotation(-Look.LatLon(10f, HomeLon - 35f), Vector3.up));
            moon.rotation = spin;
            Place();

            Game.I.Hud.ClearAll();
            Game.I.Hud.Title(true, GoHome, VisitIss);
        }

        void Update()
        {
            if (diving) return;
            var input = Game.I.Touch;
            // velocity is degrees per frame: follows the finger, then coasts back to a slow idle turn
            if (input.Busy) velocity = input.Drag * 140f;
            else velocity = Vector2.Lerp(velocity, new Vector2(4f * Time.deltaTime, 0f), Damp.K(1.5f, Time.deltaTime));

            // dragging turns the Moon under your finger
            spin = Quaternion.AngleAxis(-velocity.x, Vector3.up) * Quaternion.AngleAxis(velocity.y, Vector3.right) * spin;
            moon.rotation = spin;

            if (input.Pinch != 1f) targetDistance = Mathf.Clamp(targetDistance / input.Pinch, 1.6f, 6f);
            distance = Mathf.Lerp(distance, targetDistance, Damp.K(8f, Time.deltaTime));
            Place();

            if (input.Tapped)
            {
                var ray = cam.ScreenPointToRay(input.TapPosition);
                if (Physics.Raycast(ray, out _, 50f)) GoHome();
            }
        }

        void Place()
        {
            cam.transform.position = new Vector3(0f, 0f, -distance);
            cam.transform.rotation = Quaternion.identity;
        }

        void VisitIss()
        {
            if (!diving) StartCoroutine(FlyToEarth());
        }

        /// <summary>Turn toward Earth and race off to it; the Orbit scene takes over in the dark.</summary>
        IEnumerator FlyToEarth()
        {
            diving = true;
            Game.I.Hud.Title(false);
            var p0 = cam.transform.position;
            var r0 = cam.transform.rotation;
            var target = earth.position;
            for (float t = 0; t < 1f; t += Time.deltaTime / 2.4f)
            {
                float turn = Mathf.SmoothStep(0f, 1f, Mathf.Clamp01(t * 2f));
                float go = Mathf.Clamp01((t - 0.3f) / 0.7f);
                cam.transform.rotation = Quaternion.Slerp(r0, Quaternion.LookRotation(target - p0, Vector3.up), turn);
                cam.transform.position = Vector3.Lerp(p0, target - (target - p0).normalized * 2.2f, go * go * go);
                moon.rotation = spin = Quaternion.AngleAxis(-6f * Time.deltaTime, Vector3.up) * spin;
                if (t > 0.75f && !Game.I.Switching) Game.I.Go(Stage.Orbit);
                yield return null;
            }
            if (!Game.I.Switching) Game.I.Go(Stage.Orbit);
        }

        void GoHome()
        {
            if (!diving) StartCoroutine(Dive());
        }

        IEnumerator Dive()
        {
            diving = true;
            Game.I.Hud.Title(false);
            var from = moon.rotation;
            var to = Quaternion.Inverse(Quaternion.LookRotation(-Look.LatLon(HomeLat, HomeLon), Vector3.up));
            float d0 = distance;
            for (float t = 0; t < 1f; t += Time.deltaTime / 2.2f)
            {
                float e = Mathf.SmoothStep(0f, 1f, t);
                moon.rotation = Quaternion.Slerp(from, to, Mathf.SmoothStep(0f, 1f, Mathf.Clamp01(t * 1.6f)));
                distance = Mathf.Lerp(d0, 1.12f, e * e);
                Place();
                if (t > 0.72f && !Game.I.Switching) Game.I.Go(Stage.Pod);
                yield return null;
            }
            if (!Game.I.Switching) Game.I.Go(Stage.Pod);
        }
    }
}
