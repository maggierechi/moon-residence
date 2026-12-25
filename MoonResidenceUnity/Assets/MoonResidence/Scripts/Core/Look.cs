using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;

namespace MoonResidence
{
    /// <summary>Camera, sun, sky and post-processing set-up shared by both scenes.</summary>
    public static class Look
    {
        public static Camera MakeCamera(float near = 0.05f, float far = 4000f, float fov = 55f)
        {
            var go = new GameObject("Main Camera") { tag = "MainCamera" };
            var cam = go.AddComponent<Camera>();
            cam.nearClipPlane = near;
            cam.farClipPlane = far;
            cam.fieldOfView = fov;
            cam.clearFlags = CameraClearFlags.Skybox;
            cam.backgroundColor = Color.black;
            var data = cam.GetUniversalAdditionalCameraData();
            data.renderPostProcessing = true;
            data.renderShadows = true;
            go.AddComponent<AudioListener>();
            return cam;
        }

        public static Light MakeSun(Vector3 towardSun, float intensity, Color color)
        {
            var go = new GameObject("Sun");
            var sun = go.AddComponent<Light>();
            sun.type = LightType.Directional;
            sun.intensity = intensity;
            sun.color = color;
            sun.shadows = LightShadows.Soft;
            sun.shadowStrength = 1f;
            sun.shadowBias = 0.04f;
            sun.shadowNormalBias = 0.35f;
            go.transform.rotation = Quaternion.LookRotation(-towardSun.normalized, Vector3.up);
            RenderSettings.sun = sun;
            return sun;
        }

        public static void Sky(Material skybox)
        {
            if (skybox != null) RenderSettings.skybox = skybox;
            RenderSettings.fog = false;
            RenderSettings.defaultReflectionMode = DefaultReflectionMode.Skybox;
        }

        public static void Ambient(Color c)
        {
            RenderSettings.ambientMode = AmbientMode.Flat;
            RenderSettings.ambientLight = c;
            var sh = new SphericalHarmonicsL2();          // URP reads ambient from the probe: set it directly
            sh.AddAmbientLight(c);
            RenderSettings.ambientProbe = sh;
        }

        /// <summary>A reflection probe rendered once at start-up, so metal and gold foil reflect the sky and ground.</summary>
        public static ReflectionProbe Probe(string name, Vector3 pos, Vector3 size, int importance, int resolution = 128)
        {
            var probe = new GameObject(name).AddComponent<ReflectionProbe>();
            probe.transform.position = pos;
            probe.size = size;
            probe.importance = importance;
            probe.mode = ReflectionProbeMode.Realtime;
            probe.refreshMode = ReflectionProbeRefreshMode.OnAwake;
            probe.timeSlicingMode = ReflectionProbeTimeSlicingMode.IndividualFaces;
            probe.resolution = resolution;
            probe.farClipPlane = 3000f;
            return probe;
        }

        public static Volume PostFx(float bloom = 0.35f, float vignette = 0.22f, float exposure = 0f)
        {
            var go = new GameObject("Post Processing");
            var vol = go.AddComponent<Volume>();
            vol.isGlobal = true;
            var p = ScriptableObject.CreateInstance<VolumeProfile>();
            var tm = p.Add<Tonemapping>(true);
            tm.mode.Override(TonemappingMode.ACES);
            var b = p.Add<Bloom>(true);
            b.intensity.Override(bloom);
            b.threshold.Override(1.0f);
            b.scatter.Override(0.6f);
            var v = p.Add<Vignette>(true);
            v.intensity.Override(vignette);
            v.smoothness.Override(0.45f);
            var ca = p.Add<ColorAdjustments>(true);
            ca.postExposure.Override(exposure);
            ca.contrast.Override(8f);
            ca.saturation.Override(6f);
            vol.sharedProfile = p;
            return vol;
        }

        public static void SetExposure(Volume vol, float ev)
        {
            if (vol != null && vol.sharedProfile.TryGet(out ColorAdjustments ca)) ca.postExposure.Override(ev);
        }

        /// <summary>A sphere with outward normals and equirectangular UVs; longitude 0 faces -Z, east is +X.</summary>
        public static Mesh UvSphere(int lonSegments, int latSegments)
        {
            var verts = new Vector3[(lonSegments + 1) * (latSegments + 1)];
            var uvs = new Vector2[verts.Length];
            var normals = new Vector3[verts.Length];
            var tangents = new Vector4[verts.Length];
            int k = 0;
            for (int y = 0; y <= latSegments; y++)
            {
                float v = (float)y / latSegments;
                float lat = Mathf.Lerp(-90f, 90f, v);
                for (int x = 0; x <= lonSegments; x++)
                {
                    float u = (float)x / lonSegments;
                    float lon = Mathf.Lerp(-180f, 180f, u);
                    var p = LatLon(lat, lon);
                    verts[k] = p;
                    normals[k] = p;
                    uvs[k] = new Vector2(u, v);
                    var east = new Vector3(Mathf.Cos(lon * Mathf.Deg2Rad), 0f, Mathf.Sin(lon * Mathf.Deg2Rad));
                    tangents[k] = new Vector4(east.x, east.y, east.z, -1f);   // bitangent = cross(n, t) * w must point north (+v)
                    k++;
                }
            }
            var tris = new int[lonSegments * latSegments * 6];
            int t = 0;
            for (int y = 0; y < latSegments; y++)
            for (int x = 0; x < lonSegments; x++)
            {
                int a = y * (lonSegments + 1) + x, b = a + 1, c = a + lonSegments + 1, d = c + 1;
                tris[t++] = a; tris[t++] = c; tris[t++] = b;
                tris[t++] = b; tris[t++] = c; tris[t++] = d;
            }
            var m = new Mesh { name = "UvSphere", indexFormat = verts.Length > 65000 ? IndexFormat.UInt32 : IndexFormat.UInt16 };
            m.vertices = verts;
            m.normals = normals;
            m.tangents = tangents;
            m.uv = uvs;
            m.triangles = tris;
            m.RecalculateBounds();
            return m;
        }

        public static Vector3 LatLon(float latDeg, float lonDeg)
        {
            float la = latDeg * Mathf.Deg2Rad, lo = lonDeg * Mathf.Deg2Rad;
            return new Vector3(Mathf.Cos(la) * Mathf.Sin(lo), Mathf.Sin(la), -Mathf.Cos(la) * Mathf.Cos(lo));
        }

        public static GameObject Sphere(string name, Material mat, float radius, int lon = 96, int lat = 48)
        {
            var go = new GameObject(name);
            go.AddComponent<MeshFilter>().sharedMesh = UvSphere(lon, lat);
            var r = go.AddComponent<MeshRenderer>();
            r.sharedMaterial = mat;
            go.transform.localScale = Vector3.one * radius;
            return go;
        }

        /// <summary>Glowing tap target (exhibits, the pod pin on the globe).</summary>
        public static GameObject Marker(string name, Material mat, float size)
        {
            var go = Sphere(name, mat, size * 0.5f, 24, 12);
            var r = go.GetComponent<MeshRenderer>();
            r.shadowCastingMode = ShadowCastingMode.Off;
            r.receiveShadows = false;
            var col = go.AddComponent<SphereCollider>();
            col.radius = 2.2f;                      // generous tap area (in the sphere's unit space)
            go.AddComponent<Pulse>();
            return go;
        }
    }

    public class Pulse : MonoBehaviour
    {
        public float amount = 0.18f, speed = 2.4f;
        Vector3 baseScale;
        float phase;
        void Start() { baseScale = transform.localScale; phase = Random.value * 6f; }
        void Update() => transform.localScale = baseScale * (1f + amount * Mathf.Sin(Time.time * speed + phase));
    }
}
