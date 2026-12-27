using System;
using System.Collections;
using UnityEngine;
using UnityEngine.Networking;

namespace MoonResidence
{
    /// <summary>
    /// Where the International Space Station is right now. Asks the free wheretheiss.at service for two
    /// positions a minute apart (to know which way it is heading), then keeps it moving smoothly on a
    /// circular orbit between updates. Without a connection it flies a simulated orbit instead.
    /// </summary>
    public class IssTracker : MonoBehaviour
    {
        const string Api = "https://api.wheretheiss.at/v1/satellites/25544/positions?timestamps={0},{1}&units=kilometers";
        const float RefreshSeconds = 20f;

        public const float EarthRadiusKm = 6371f;
        const double Inclination = 51.64;                 // degrees
        const double PeriodSeconds = 92.68 * 60.0;        // one lap of Earth
        const double EarthTurnDegPerSecond = 360.0 / 86164.1;

        // orbit state: argument of latitude u (how far round the orbit from the ascending node)
        // and the Earth-fixed longitude of the ascending node
        double u, nodeLon;
        double lastSync;

        public bool Live { get; private set; }
        public float AltitudeKm { get; private set; } = 418f;
        public float SpeedKmh { get; private set; } = 27580f;
        public float Latitude { get; private set; }
        public float Longitude { get; private set; }
        /// <summary>Degrees travelled around the orbit; grows forever (used to turn the stars).</summary>
        public double OrbitAngle { get; private set; }

        [Serializable] class Position { public float latitude, longitude, altitude, velocity; public double timestamp; }
        [Serializable] class Positions { public Position[] items; }

        void Awake()
        {
            // offline start: a plausible orbit, so the scene works on a plane too
            double now = Now();
            u = (now % PeriodSeconds) / PeriodSeconds * 360.0;
            nodeLon = -(now * EarthTurnDegPerSecond) % 360.0;
            Step(0);
        }

        void OnEnable() => StartCoroutine(Poll());

        static double Now() => (DateTime.UtcNow - new DateTime(1970, 1, 1, 0, 0, 0, DateTimeKind.Utc)).TotalSeconds;

        IEnumerator Poll()
        {
            while (true)
            {
                long t0 = (long)Now();
                using (var req = UnityWebRequest.Get(string.Format(Api, t0, t0 + 60)))
                {
                    req.timeout = 10;
                    yield return req.SendWebRequest();
                    if (req.result == UnityWebRequest.Result.Success)
                    {
                        try
                        {
                            // JsonUtility can't read a bare array: wrap it
                            var list = JsonUtility.FromJson<Positions>("{\"items\":" + req.downloadHandler.text + "}");
                            if (list?.items != null && list.items.Length >= 2) Sync(list.items[0], list.items[1]);
                        }
                        catch (Exception e) { Debug.LogWarning("Moon Residence: ISS position unreadable: " + e.Message); }
                    }
                    else if (Live && Now() - lastSync > 120) Live = false;
                }
                yield return new WaitForSecondsRealtime(RefreshSeconds);
            }
        }

        void Sync(Position a, Position b)
        {
            double i = Inclination * Mathf.Deg2Rad;
            double sinU = Math.Max(-1, Math.Min(1, Math.Sin(a.latitude * Mathf.Deg2Rad) / Math.Sin(i)));
            bool ascending = b.latitude >= a.latitude;
            double newU = Math.Asin(sinU) * Mathf.Rad2Deg;
            if (!ascending) newU = 180.0 - newU;
            double ur = newU * Mathf.Deg2Rad;
            double alongEquator = Math.Atan2(Math.Cos(i) * Math.Sin(ur), Math.Cos(ur)) * Mathf.Rad2Deg;
            double newNode = a.longitude - alongEquator;

            // the sample is for a.timestamp; bring it to now
            double age = Now() - a.timestamp;
            double du = Wrap180(newU + age * 360.0 / PeriodSeconds - u);
            u += du;                                    // keep u continuous so OrbitAngle never jumps far
            nodeLon = newNode - age * EarthTurnDegPerSecond;
            OrbitAngle += du;
            if (a.altitude > 100) AltitudeKm = a.altitude;
            if (a.velocity > 1000) SpeedKmh = a.velocity;
            Live = true;
            lastSync = Now();
            Step(0);
        }

        static double Wrap180(double d) { d %= 360.0; if (d > 180) d -= 360; if (d < -180) d += 360; return d; }

        void Update() => Step(Time.deltaTime);

        void Step(double dt)
        {
            double du = dt * 360.0 / PeriodSeconds;
            u += du;
            OrbitAngle += du;
            nodeLon -= dt * EarthTurnDegPerSecond;
            Geo(u, nodeLon, out var lat, out var lon);
            Latitude = (float)lat;
            Longitude = (float)lon;
        }

        static void Geo(double uDeg, double nodeDeg, out double lat, out double lon)
        {
            double i = Inclination * Mathf.Deg2Rad, ur = uDeg * Mathf.Deg2Rad;
            lat = Math.Asin(Math.Sin(i) * Math.Sin(ur)) * Mathf.Rad2Deg;
            lon = nodeDeg + Math.Atan2(Math.Cos(i) * Math.Sin(ur), Math.Cos(ur)) * Mathf.Rad2Deg;
            lon = Wrap180(lon);
        }

        /// <summary>Unit vector from Earth's centre to the point below the ISS, in Earth's own frame (Look.LatLon axes).</summary>
        public Vector3 Down() => Look.LatLon(Latitude, Longitude);

        /// <summary>Direction the ISS is flying over the ground, in Earth's own frame (unit, tangent to the surface).</summary>
        public Vector3 Heading()
        {
            Geo(u + 0.05, nodeLon - 0.05 / 360.0 * PeriodSeconds * EarthTurnDegPerSecond, out var lat, out var lon);
            var ahead = Look.LatLon((float)lat, (float)lon);
            var here = Down();
            var h = ahead - here;
            return Vector3.ProjectOnPlane(h, here).normalized;
        }

        /// <summary>Point below the Sun right now (degrees), from the date and UTC time.</summary>
        public static Vector2 Subsolar()
        {
            var t = DateTime.UtcNow;
            float decl = -23.44f * Mathf.Cos(Mathf.Deg2Rad * 360f / 365f * (t.DayOfYear + 10));
            float hours = t.Hour + t.Minute / 60f + t.Second / 3600f;
            float lon = -15f * (hours - 12f);
            return new Vector2(decl, lon);
        }

        public string Where()
        {
            string ns = Latitude >= 0 ? "N" : "S", ew = Longitude >= 0 ? "E" : "W";
            return $"Over {Mathf.Abs(Latitude):0.0}° {ns}, {Mathf.Abs(Longitude):0.0}° {ew}";
        }
    }
}
