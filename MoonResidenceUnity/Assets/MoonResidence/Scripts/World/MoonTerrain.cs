using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Rendering;

namespace MoonResidence
{
    /// <summary>
    /// The mare around home: rolling ground, craters with raised rims, scattered boulders, and a coarse outer ring
    /// out to the horizon. Built from code at start-up (same seed every time). The pod and the Apollo 11 site
    /// stand on flattened pads at height 0. HeightAt matches the rendered triangles exactly, so wheels and boots
    /// touch the surface you see.
    /// </summary>
    public class MoonTerrain : MonoBehaviour
    {
        public struct Obstacle { public Vector2 c; public float r; }

        public const float MinX = -300f, MinZ = -220f, Size = 800f, Cell = 3.2f;
        const int Cells = 250, Chunk = 50;

        public Vector2 PodPad = Vector2.zero, SitePad = new Vector2(150f, 430f);
        public float PodPadRadius = 14f, SitePadRadius = 36f;
        public readonly List<Obstacle> Obstacles = new List<Obstacle>();

        float[,] h;
        readonly List<Vector4> craters = new List<Vector4>();   // x, z, radius, depth

        public static MoonTerrain Build(MoonAssets a, Vector2 pod, Vector2 site)
        {
            var t = new GameObject("Moon terrain").AddComponent<MoonTerrain>();
            t.PodPad = pod;
            t.SitePad = site;
            t.Generate(a);
            return t;
        }

        void Generate(MoonAssets a)
        {
            var rng = new System.Random(1969);
            for (int i = 0; i < 90; i++)
            {
                float r = Mathf.Lerp(4f, 46f, Mathf.Pow((float)rng.NextDouble(), 2.6f));
                var c = new Vector2(MinX + (float)rng.NextDouble() * Size, MinZ + (float)rng.NextDouble() * Size);
                if (Vector2.Distance(c, PodPad) < PodPadRadius + r + 12f) continue;
                if (Vector2.Distance(c, SitePad) < SitePadRadius + r + 12f) continue;
                // big craters stay off the straight line home -> site so the drive is fun, not a maze
                if (r > 14f && DistanceToSegment(c, PodPad, SitePad) < r + 8f) continue;
                craters.Add(new Vector4(c.x, c.y, r, r * Mathf.Lerp(0.12f, 0.2f, (float)rng.NextDouble())));
            }

            h = new float[Cells + 1, Cells + 1];
            for (int j = 0; j <= Cells; j++)
            for (int i = 0; i <= Cells; i++)
                h[i, j] = Height(MinX + i * Cell, MinZ + j * Cell);

            var mat = a ? a.terrain : null;
            for (int cz = 0; cz < Cells; cz += Chunk)
            for (int cx = 0; cx < Cells; cx += Chunk)
                MakeChunk(cx, cz, mat);

            MakeHorizon(mat);
            if (a && a.rocks) ScatterRocks(a.rocks, rng);
        }

        static float DistanceToSegment(Vector2 p, Vector2 a, Vector2 b)
        {
            var ab = b - a;
            float t = Mathf.Clamp01(Vector2.Dot(p - a, ab) / ab.sqrMagnitude);
            return Vector2.Distance(p, a + ab * t);
        }

        /// <summary>The underlying smooth height field, before it is turned into triangles.</summary>
        public float Height(float x, float z)
        {
            float n = 0f;
            n += (Mathf.PerlinNoise(x * 0.0055f + 13.1f, z * 0.0055f + 7.7f) - 0.5f) * 9f;
            n += (Mathf.PerlinNoise(x * 0.021f + 3.3f, z * 0.021f + 1.9f) - 0.5f) * 2.2f;
            n += (Mathf.PerlinNoise(x * 0.09f + 9.4f, z * 0.09f + 4.2f) - 0.5f) * 0.45f;
            foreach (var c in craters)
            {
                float d = Vector2.Distance(new Vector2(x, z), new Vector2(c.x, c.y));
                float r = c.z, depth = c.w;
                if (d > r * 2.2f) continue;
                float q = d / r;
                if (q < 1f) n += depth * (q * q - 1f) + depth * 0.28f * Mathf.Exp(-Mathf.Pow((q - 1f) / 0.22f, 2f));
                else n += depth * 0.28f * Mathf.Exp(-Mathf.Pow((q - 1f) / 0.32f, 2f));
            }
            var p = new Vector2(x, z);
            float podMask = Mathf.SmoothStep(0f, 1f, Mathf.InverseLerp(PodPadRadius, PodPadRadius + 30f, Vector2.Distance(p, PodPad)));
            float siteMask = Mathf.SmoothStep(0f, 1f, Mathf.InverseLerp(SitePadRadius, SitePadRadius + 36f, Vector2.Distance(p, SitePad)));
            float flat = (Mathf.PerlinNoise(x * 0.3f, z * 0.3f) - 0.5f) * 0.04f;   // tiny unevenness on the pads
            return Mathf.Lerp(flat - 0.03f, n, podMask * siteMask);
        }

        /// <summary>Height of the rendered surface (the same triangles the GPU draws).</summary>
        public float HeightAt(float x, float z)
        {
            float gx = (x - MinX) / Cell, gz = (z - MinZ) / Cell;
            if (gx < 0f || gz < 0f || gx >= Cells || gz >= Cells) return Height(x, z) - 0.6f;
            int i = (int)gx, j = (int)gz;
            float fx = gx - i, fz = gz - j;
            float a = h[i, j], b = h[i + 1, j], c = h[i, j + 1], d = h[i + 1, j + 1];
            return fx + fz <= 1f ? a + (b - a) * fx + (c - a) * fz : d + (c - d) * (1f - fx) + (b - d) * (1f - fz);
        }

        public float HeightAt(Vector3 p) => HeightAt(p.x, p.z);

        public Vector3 NormalAt(float x, float z)
        {
            const float e = 0.6f;
            float dx = HeightAt(x + e, z) - HeightAt(x - e, z);
            float dz = HeightAt(x, z + e) - HeightAt(x, z - e);
            return new Vector3(-dx, 2f * e, -dz).normalized;
        }

        public bool Inside(Vector3 p, float margin) =>
            p.x > MinX + margin && p.z > MinZ + margin && p.x < MinX + Size - margin && p.z < MinZ + Size - margin;

        void MakeChunk(int cx, int cz, Material mat)
        {
            int n = Chunk + 1;
            var v = new Vector3[n * n];
            var nor = new Vector3[n * n];
            var uv = new Vector2[n * n];
            var tan = new Vector4[n * n];
            for (int j = 0; j < n; j++)
            for (int i = 0; i < n; i++)
            {
                int gi = cx + i, gj = cz + j;
                float x = MinX + gi * Cell, z = MinZ + gj * Cell;
                int k = j * n + i;
                v[k] = new Vector3(x, h[gi, gj], z);
                float hl = h[Mathf.Max(0, gi - 1), gj], hr = h[Mathf.Min(Cells, gi + 1), gj];
                float hd = h[gi, Mathf.Max(0, gj - 1)], hu = h[gi, Mathf.Min(Cells, gj + 1)];
                nor[k] = new Vector3(hl - hr, 2f * Cell, hd - hu).normalized;
                uv[k] = new Vector2(x, z);
                tan[k] = new Vector4(1f, 0f, 0f, -1f);
            }
            var tris = new int[Chunk * Chunk * 6];
            int t = 0;
            for (int j = 0; j < Chunk; j++)
            for (int i = 0; i < Chunk; i++)
            {
                int a = j * n + i, b = a + 1, c = a + n, d = c + 1;
                tris[t++] = a; tris[t++] = c; tris[t++] = b;
                tris[t++] = b; tris[t++] = c; tris[t++] = d;
            }
            var m = new Mesh { name = $"Terrain {cx},{cz}" };
            m.vertices = v;
            m.normals = nor;
            m.tangents = tan;
            m.uv = uv;
            m.triangles = tris;
            m.RecalculateBounds();
            var go = new GameObject(m.name);
            go.transform.SetParent(transform, false);
            go.AddComponent<MeshFilter>().sharedMesh = m;
            var r = go.AddComponent<MeshRenderer>();
            r.sharedMaterial = mat;
            r.shadowCastingMode = ShadowCastingMode.On;
            go.isStatic = true;
        }

        /// <summary>A coarse ring of ground out to 2.5 km so the Moon has a horizon instead of an edge.</summary>
        void MakeHorizon(Material mat)
        {
            const int N = 80;
            const float half = 2600f;
            var centre = new Vector2(MinX + Size / 2f, MinZ + Size / 2f);
            float step = half * 2f / N;
            var v = new Vector3[(N + 1) * (N + 1)];
            var uv = new Vector2[v.Length];
            var tan = new Vector4[v.Length];
            for (int j = 0; j <= N; j++)
            for (int i = 0; i <= N; i++)
            {
                float x = centre.x - half + i * step, z = centre.y - half + j * step;
                float d = Vector2.Distance(new Vector2(x, z), centre);
                float y = Height(x, z) - 0.6f - d * d / (2f * 1737400f);   // the Moon curves away
                int k = j * (N + 1) + i;
                v[k] = new Vector3(x, y, z);
                uv[k] = new Vector2(x, z);
                tan[k] = new Vector4(1f, 0f, 0f, -1f);
            }
            var tris = new int[N * N * 6];
            int t = 0;
            for (int j = 0; j < N; j++)
            for (int i = 0; i < N; i++)
            {
                int a = j * (N + 1) + i, b = a + 1, c = a + N + 1, d = c + 1;
                tris[t++] = a; tris[t++] = c; tris[t++] = b;
                tris[t++] = b; tris[t++] = c; tris[t++] = d;
            }
            var m = new Mesh { name = "Horizon", indexFormat = IndexFormat.UInt32 };
            m.vertices = v;
            m.uv = uv;
            m.tangents = tan;
            m.triangles = tris;
            m.RecalculateNormals();
            m.RecalculateBounds();
            var go = new GameObject("Horizon");
            go.transform.SetParent(transform, false);
            go.AddComponent<MeshFilter>().sharedMesh = m;
            var r = go.AddComponent<MeshRenderer>();
            r.sharedMaterial = mat;
            r.shadowCastingMode = ShadowCastingMode.Off;
        }

        void ScatterRocks(GameObject rocksPrefab, System.Random rng)
        {
            var kinds = new List<(Mesh mesh, Material[] mats, Quaternion rot, float scale)>();
            foreach (var mf in rocksPrefab.GetComponentsInChildren<MeshFilter>())
            {
                var mr = mf.GetComponent<MeshRenderer>();
                kinds.Add((mf.sharedMesh, mr.sharedMaterials, mf.transform.rotation, mf.transform.lossyScale.x));
            }
            if (kinds.Count == 0) return;
            var parent = new GameObject("Rocks").transform;
            parent.SetParent(transform, false);
            int placed = 0;
            for (int tries = 0; tries < 4000 && placed < 520; tries++)
            {
                var p = new Vector2(MinX + 10f + (float)rng.NextDouble() * (Size - 20f), MinZ + 10f + (float)rng.NextDouble() * (Size - 20f));
                float size = Mathf.Lerp(0.15f, 2.6f, Mathf.Pow((float)rng.NextDouble(), 4f));
                // more rocks near crater rims (ejecta), fewer on the open plain
                float nearRim = 0f;
                foreach (var c in craters)
                {
                    float q = Vector2.Distance(p, new Vector2(c.x, c.y)) / c.z;
                    nearRim = Mathf.Max(nearRim, Mathf.Exp(-Mathf.Pow((q - 1.15f) / 0.4f, 2f)));
                }
                if (rng.NextDouble() > 0.18 + 0.8 * nearRim) continue;
                if (Vector2.Distance(p, PodPad) < PodPadRadius + 2f) continue;
                if (Vector2.Distance(p, SitePad) < 24f) continue;
                if (size > 0.8f && DistanceToSegment(p, PodPad, SitePad) < 7f) continue;

                var k = kinds[rng.Next(kinds.Count)];
                var go = new GameObject("Rock");
                go.transform.SetParent(parent, false);
                go.AddComponent<MeshFilter>().sharedMesh = k.mesh;
                var r = go.AddComponent<MeshRenderer>();
                r.sharedMaterials = k.mats;
                r.shadowCastingMode = size < 0.35f ? ShadowCastingMode.Off : ShadowCastingMode.On;
                float y = HeightAt(p.x, p.y) - size * 0.18f;
                go.transform.SetPositionAndRotation(new Vector3(p.x, y, p.y),
                    Quaternion.Euler(0f, (float)rng.NextDouble() * 360f, 0f) * k.rot);
                go.transform.localScale = Vector3.one * (k.scale * size);
                go.isStatic = true;
                if (size > 0.9f) Obstacles.Add(new Obstacle { c = p, r = size * 0.45f });
                placed++;
            }
        }
    }
}
