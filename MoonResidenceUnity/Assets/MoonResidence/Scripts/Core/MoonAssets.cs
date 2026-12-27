using UnityEngine;

namespace MoonResidence
{
    /// <summary>Everything the scenes build themselves from. Filled in by Moon Residence > Set Up Project
    /// and stored at Resources/MoonAssets.asset.</summary>
    public class MoonAssets : ScriptableObject
    {
        [Header("Models")]
        public GameObject pod;
        public GameObject rover;
        public GameObject girl;
        public GameObject apolloSite;
        public GameObject rocks;
        public GameObject iss;

        [Header("Materials")]
        public Material terrain;
        public Material skybox;
        public Material moonGlobe;
        public Material earth;
        public Material marker;
        public Material dust;
        public Material earthOrbit;     // Earth up close, for the ISS
        public Material starSphere;     // the stars on a sphere seen from inside (it can turn any way, unlike a skybox)
        public Material atmosphere;     // the glow along Earth's edge

        static MoonAssets cached;

        public static MoonAssets Load()
        {
            if (cached == null) cached = Resources.Load<MoonAssets>("MoonAssets");
            if (cached == null) Debug.LogError("Moon Residence: Resources/MoonAssets is missing. Run 'Moon Residence > Set Up Project'.");
            return cached;
        }
    }
}
