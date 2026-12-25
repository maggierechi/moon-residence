using System.Collections.Generic;
using UnityEngine;

namespace MoonResidence
{
    /// <summary>Finding the named empties (ANCHOR_*, LIGHT_*) that the Blender scripts place in each model.</summary>
    public static class Find
    {
        public static Transform Child(Transform root, string name)
        {
            if (root == null) return null;
            if (root.name == name) return root;
            for (int i = 0; i < root.childCount; i++)
            {
                var t = Child(root.GetChild(i), name);
                if (t != null) return t;
            }
            return null;
        }

        public static List<Transform> StartingWith(Transform root, string prefix, List<Transform> into = null)
        {
            into ??= new List<Transform>();
            if (root == null) return into;
            if (root.name.StartsWith(prefix)) into.Add(root);
            for (int i = 0; i < root.childCount; i++) StartingWith(root.GetChild(i), prefix, into);
            return into;
        }

        public static Vector3 Pos(Transform root, string name, Vector3 fallback)
        {
            var t = Child(root, name);
            if (t == null)
            {
                Debug.LogWarning($"Moon Residence: anchor '{name}' not found under {root?.name}");
                return fallback;
            }
            return t.position;
        }
    }

    public static class Damp
    {
        /// <summary>Frame-rate independent smoothing factor: lerp(a, b, Damp.K(rate, dt)).</summary>
        public static float K(float rate, float dt) => 1f - Mathf.Exp(-rate * dt);

        public static Vector3 Flat(Vector3 v) => new Vector3(v.x, 0f, v.z);

        public static float Yaw(Vector3 dir) => Mathf.Atan2(dir.x, dir.z) * Mathf.Rad2Deg;

        public static Vector3 FromYaw(float deg) => new Vector3(Mathf.Sin(deg * Mathf.Deg2Rad), 0f, Mathf.Cos(deg * Mathf.Deg2Rad));
    }

    /// <summary>Wraps an imported model in a parent whose forward (+Z) is the model's real front.
    /// Blender and Unity disagree on axes; this keeps game code simple and axis-agnostic.</summary>
    public static class Rig
    {
        public static Transform Wrap(GameObject model, Vector3 frontWorld, string name)
        {
            var rig = new GameObject(name).transform;
            rig.position = model.transform.position;
            var f = Damp.Flat(frontWorld);
            rig.rotation = f.sqrMagnitude > 1e-6f ? Quaternion.LookRotation(f.normalized, Vector3.up) : Quaternion.identity;
            model.transform.SetParent(rig, true);
            return rig;
        }
    }
}
