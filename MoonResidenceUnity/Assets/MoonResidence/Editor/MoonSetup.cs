using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using UnityEditor;
using UnityEditor.Rendering.Universal.ShaderGUI;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.Rendering;
using UnityEngine.Rendering.Universal;
using UnityEngine.SceneManagement;
using UnityEngine.UIElements;

namespace MoonResidence.EditorTools
{
    /// <summary>
    /// One click from an empty Unity project to a playable Moon Residence:
    /// render pipeline (URP), texture and model import settings, materials from the Blender manifests,
    /// UI settings, the two scenes, and iPhone/Android player settings.
    /// Runs by itself the first time the project is opened; run it again any time from the menu
    /// (Moon Residence > Set Up Project). Safe to repeat. Batch mode: -executeMethod MoonResidence.EditorTools.MoonSetup.Batch
    /// </summary>
    [InitializeOnLoad]
    public static class MoonSetup
    {
        const string Root = "Assets/MoonResidence";
        const string Art = Root + "/Art";
        const string Models = Art + "/Models";
        const string Materials = Art + "/Materials";
        const string Generated = Art + "/Textures/Generated";
        const string Settings = Root + "/Settings";
        const string Resources = Root + "/Resources";
        const string Scenes = Root + "/Scenes";
        const string BundleId = "com.moonresidence.app";

        static readonly string[] LoopingClips = { "Idle", "Walk", "Sit", "Drive" };
        static readonly string[] Clips = { "Idle", "Walk", "Sit", "Drive", "Grab", "PutOnHelmet", "Wave" };

        static MoonSetup()
        {
            EditorApplication.delayCall += () =>
            {
                if (Application.isBatchMode || EditorApplication.isPlayingOrWillChangePlaymode) return;
                if (File.Exists(Resources + "/MoonAssets.asset") || SessionState.GetBool("MoonSetupTried", false)) return;
                SessionState.SetBool("MoonSetupTried", true);
                Run();
            };
        }

        public static void Batch()
        {
            try { Run(); EditorApplication.Exit(0); }
            catch (Exception e) { Debug.LogException(e); EditorApplication.Exit(1); }
        }

        [MenuItem("Moon Residence/Set Up Project", priority = 0)]
        public static void Run()
        {
            try
            {
                Step("Player settings", 0.02f); PlayerSetup();
                Step("Render pipeline", 0.06f); var rp = PipelineSetup();
                Step("Textures", 0.12f); TextureSetup();
                Step("Materials", 0.35f); var made = MaterialSetup();
                Step("Models", 0.5f); ModelSetup(made);
                Step("Scene materials", 0.8f); var assets = AssetsSetup(made);
                Step("Interface", 0.88f); UiSetup();
                Step("Scenes", 0.93f); SceneSetup();
                AssetDatabase.SaveAssets();
                Debug.Log($"Moon Residence: project set up with {rp.name}. Press Play (the Globe scene is open).");
            }
            finally { EditorUtility.ClearProgressBar(); }
        }

        [MenuItem("Moon Residence/Open Globe Scene", priority = 20)]
        static void OpenGlobe() => EditorSceneManager.OpenScene(Scenes + "/Globe.unity");

        [MenuItem("Moon Residence/Open World Scene (start in the pod)", priority = 21)]
        static void OpenWorld() => EditorSceneManager.OpenScene(Scenes + "/World.unity");

        static void Step(string what, float p)
        {
            if (!Application.isBatchMode) EditorUtility.DisplayProgressBar("Moon Residence", what + "…", p);
            Debug.Log("Moon Residence setup: " + what);
        }

        static void Folder(string path)
        {
            if (AssetDatabase.IsValidFolder(path)) return;
            var parent = Path.GetDirectoryName(path).Replace('\\', '/');
            Folder(parent);
            AssetDatabase.CreateFolder(parent, Path.GetFileName(path));
        }

        // ------------------------------------------------------------------------------------------ player

        static void PlayerSetup()
        {
            PlayerSettings.companyName = "Moon Residence";
            PlayerSettings.productName = "Moon Residence";
            PlayerSettings.colorSpace = ColorSpace.Linear;
            PlayerSettings.defaultInterfaceOrientation = UIOrientation.Portrait;
            PlayerSettings.statusBarHidden = true;
            PlayerSettings.iOS.targetOSVersionString = "15.0";
            PlayerSettings.Android.minSdkVersion = AndroidSdkVersions.AndroidApiLevel26;
            PlayerSettings.SplashScreen.showUnityLogo = false;
#if UNITY_2021_2_OR_NEWER
            PlayerSettings.SetApplicationIdentifier(UnityEditor.Build.NamedBuildTarget.iOS, BundleId);
            PlayerSettings.SetApplicationIdentifier(UnityEditor.Build.NamedBuildTarget.Android, BundleId);
            PlayerSettings.SetScriptingBackend(UnityEditor.Build.NamedBuildTarget.Android, ScriptingImplementation.IL2CPP);
#else
            PlayerSettings.SetApplicationIdentifier(BuildTargetGroup.iOS, BundleId);
            PlayerSettings.SetApplicationIdentifier(BuildTargetGroup.Android, BundleId);
            PlayerSettings.SetScriptingBackend(BuildTargetGroup.Android, ScriptingImplementation.IL2CPP);
#endif
            PlayerSettings.Android.targetArchitectures = AndroidArchitecture.ARM64;
        }

        // ------------------------------------------------------------------------------------------ URP

        static UniversalRenderPipelineAsset PipelineSetup()
        {
            Folder(Settings);
            string path = Settings + "/MoonURP.asset", rendererPath = Settings + "/MoonURP_Renderer.asset";
            var rp = AssetDatabase.LoadAssetAtPath<UniversalRenderPipelineAsset>(path);
            if (rp == null)
            {
                rp = UniversalRenderPipelineAsset.Create();
                AssetDatabase.CreateAsset(rp, path);
                var data = rp.LoadBuiltinRendererData();           // writes Assets/UniversalRenderer.asset
                var made = AssetDatabase.GetAssetPath(data);
                if (!string.IsNullOrEmpty(made) && made != rendererPath)
                {
                    AssetDatabase.DeleteAsset(rendererPath);
                    AssetDatabase.MoveAsset(made, rendererPath);
                }
            }
            var renderer = AssetDatabase.LoadAssetAtPath<UniversalRendererData>(rendererPath);

            rp.supportsHDR = true;
            rp.msaaSampleCount = 4;
            rp.renderScale = 1f;
            rp.shadowDistance = 90f;
            rp.shadowCascadeCount = 2;
            rp.mainLightShadowmapResolution = 2048;
            rp.supportsCameraDepthTexture = true;
            rp.colorGradingMode = ColorGradingMode.LowDynamicRange;
            rp.useSRPBatcher = true;
            rp.maxAdditionalLightsCount = 8;
            var so = new SerializedObject(rp);
            Set(so, "m_SoftShadowsSupported", true);
            Set(so, "m_AdditionalLightShadowsSupported", true);
            Set(so, "m_AnyShadowsSupported", true);
            Set(so, "m_AdditionalLightsRenderingMode", (int)LightRenderingMode.PerPixel);
            Set(so, "m_AdditionalLightsShadowmapResolution", 1024);
            so.ApplyModifiedPropertiesWithoutUndo();
            EditorUtility.SetDirty(rp);

            if (renderer != null)
            {
                renderer.renderingMode = RenderingMode.ForwardPlus;  // many small lights in the pod
                AddFeature<ScreenSpaceAmbientOcclusion>(renderer);
                EditorUtility.SetDirty(renderer);
            }

#if UNITY_6000_0_OR_NEWER
            GraphicsSettings.defaultRenderPipeline = rp;
#else
            GraphicsSettings.renderPipelineAsset = rp;
#endif
            // every quality level uses it too (mobile defaults to a lower level)
            int current = QualitySettings.GetQualityLevel();
            for (int i = 0; i < QualitySettings.names.Length; i++)
            {
                QualitySettings.SetQualityLevel(i, false);
                QualitySettings.renderPipeline = rp;
            }
            QualitySettings.SetQualityLevel(current, false);
            AssetDatabase.SaveAssets();
            return rp;
        }

        static void Set(SerializedObject so, string prop, bool v) { var p = so.FindProperty(prop); if (p != null) p.boolValue = v; }
        static void Set(SerializedObject so, string prop, int v)
        {
            var p = so.FindProperty(prop);
            if (p == null) return;
            if (p.propertyType == SerializedPropertyType.Enum) p.enumValueIndex = v; else p.intValue = v;
        }

        /// <summary>Same steps as the "Add Renderer Feature" button in the renderer inspector.</summary>
        static void AddFeature<T>(ScriptableRendererData data) where T : ScriptableRendererFeature
        {
            if (data.rendererFeatures.Any(f => f is T)) return;
            var feature = ScriptableObject.CreateInstance<T>();
            feature.name = typeof(T).Name;
            AssetDatabase.AddObjectToAsset(feature, data);
            AssetDatabase.TryGetGUIDAndLocalFileIdentifier(feature, out string _, out long localId);
            var so = new SerializedObject(data);
            var list = so.FindProperty("m_RendererFeatures");
            var map = so.FindProperty("m_RendererFeatureMap");
            list.arraySize++;
            list.GetArrayElementAtIndex(list.arraySize - 1).objectReferenceValue = feature;
            map.arraySize++;
            map.GetArrayElementAtIndex(map.arraySize - 1).longValue = localId;
            so.ApplyModifiedPropertiesWithoutUndo();
            EditorUtility.SetDirty(data);
            AssetDatabase.SaveAssets();
        }

        // ------------------------------------------------------------------------------------------ manifests

        [Serializable] class Manifest { public MaterialSpec[] materials; }

        [Serializable]
        class MaterialSpec
        {
            public string name;
            public float[] baseColor, tiling, emission;
            public float metallic, smoothness, normalStrength = 1f;
            public bool doubleSided, alphaClip, transparent;
            public string baseMap, normalMap, maskMap;
        }

        static Dictionary<string, Manifest> ReadManifests()
        {
            var all = new Dictionary<string, Manifest>();
            foreach (var path in Directory.GetFiles(Models, "*.unity.json"))
            {
                var asset = Path.GetFileName(path).Replace(".unity.json", "");
                all[asset] = JsonUtility.FromJson<Manifest>(File.ReadAllText(path));
            }
            return all;
        }

        // ------------------------------------------------------------------------------------------ textures

        static void TextureSetup()
        {
            var normals = new HashSet<string>();
            var masks = new HashSet<string>();
            var cutouts = new HashSet<string>();
            foreach (var m in ReadManifests().Values)
            foreach (var s in m.materials)
            {
                if (!string.IsNullOrEmpty(s.normalMap)) normals.Add(Art + "/" + s.normalMap);
                if (!string.IsNullOrEmpty(s.maskMap)) masks.Add(Art + "/" + s.maskMap);
                if (!string.IsNullOrEmpty(s.baseMap) && (s.alphaClip || s.transparent)) cutouts.Add(Art + "/" + s.baseMap);
            }
            normals.Add(Generated + "/moon_normal_2k.png");
            MakeSoftDot();

            AssetDatabase.StartAssetEditing();
            try
            {
                foreach (var guid in AssetDatabase.FindAssets("t:Texture2D", new[] { Art + "/Textures" }))
                {
                    var path = AssetDatabase.GUIDToAssetPath(guid);
                    if (!(AssetImporter.GetAtPath(path) is TextureImporter ti)) continue;
                    bool changed = false;
                    void Want<TV>(TV current, TV wanted, Action<TV> apply)
                    {
                        if (EqualityComparer<TV>.Default.Equals(current, wanted)) return;
                        apply(wanted);
                        changed = true;
                    }
                    var name = Path.GetFileNameWithoutExtension(path);
                    bool isNormal = normals.Contains(path);
                    bool isMask = masks.Contains(path);
                    bool big = name.Contains("_4k") || name.StartsWith("stars");
                    Want(ti.textureType, isNormal ? TextureImporterType.NormalMap : TextureImporterType.Default, v => ti.textureType = v);
                    Want(ti.sRGBTexture, !(isNormal || isMask), v => ti.sRGBTexture = v);
                    Want(ti.alphaIsTransparency, cutouts.Contains(path) || name.StartsWith("fx_"), v => ti.alphaIsTransparency = v);
                    Want(ti.maxTextureSize, big ? 4096 : 2048, v => ti.maxTextureSize = v);
                    Want(ti.textureCompression, TextureImporterCompression.CompressedHQ, v => ti.textureCompression = v);
                    Want(ti.anisoLevel, 4, v => ti.anisoLevel = v);
                    if (name.StartsWith("stars") || name.StartsWith("moon_color") || name.StartsWith("moon_normal") || name.StartsWith("earth"))
                    {
                        Want(ti.wrapModeU, TextureWrapMode.Repeat, v => ti.wrapModeU = v);
                        Want(ti.wrapModeV, TextureWrapMode.Clamp, v => ti.wrapModeV = v);
                    }
                    if (name.StartsWith("poster") || name.StartsWith("plaque") || name.StartsWith("flag") || name.StartsWith("bootprint") || name.StartsWith("fx_"))
                        Want(ti.wrapMode, TextureWrapMode.Clamp, v => ti.wrapMode = v);
                    if (changed) ti.SaveAndReimport();
                }
            }
            finally { AssetDatabase.StopAssetEditing(); }
        }

        static void MakeSoftDot()
        {
            var path = Art + "/Textures/Fx/fx_soft_dot.png";
            if (File.Exists(path)) return;
            Directory.CreateDirectory(Path.GetDirectoryName(path));
            const int n = 64;
            var tex = new Texture2D(n, n, TextureFormat.RGBA32, false);
            for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++)
            {
                float d = new Vector2(x - n / 2f + 0.5f, y - n / 2f + 0.5f).magnitude / (n / 2f);
                float a = Mathf.Clamp01(1f - d);
                tex.SetPixel(x, y, new Color(1f, 1f, 1f, a * a * (3f - 2f * a)));
            }
            File.WriteAllBytes(path, tex.EncodeToPNG());
            UnityEngine.Object.DestroyImmediate(tex);
            AssetDatabase.ImportAsset(path);
        }

        // ------------------------------------------------------------------------------------------ materials

        static Shader Lit => Shader.Find("Universal Render Pipeline/Lit");

        static T Load<T>(string relToArt) where T : UnityEngine.Object =>
            string.IsNullOrEmpty(relToArt) ? null : AssetDatabase.LoadAssetAtPath<T>(Art + "/" + relToArt);

        /// <summary>Creates or refreshes every material listed in the manifests. Key: "asset/material".</summary>
        static Dictionary<string, Material> MaterialSetup()
        {
            var made = new Dictionary<string, Material>();
            foreach (var kv in ReadManifests())
            {
                foreach (var s in kv.Value.materials)
                {
                    var folder = s.name.StartsWith("MR_") ? Materials + "/Shared" : Materials + "/" + kv.Key;
                    Folder(folder);
                    var path = folder + "/" + s.name + ".mat";
                    var m = AssetDatabase.LoadAssetAtPath<Material>(path);
                    if (m == null)
                    {
                        m = new Material(Lit) { name = s.name };
                        AssetDatabase.CreateAsset(m, path);
                    }
                    else if (m.shader != Lit) m.shader = Lit;
                    Apply(m, s);
                    EditorUtility.SetDirty(m);
                    made[kv.Key + "/" + s.name] = m;
                }
            }
            AssetDatabase.SaveAssets();
            return made;
        }

        static void Apply(Material m, MaterialSpec s)
        {
            var c = s.baseColor != null && s.baseColor.Length >= 3
                ? new Color(s.baseColor[0], s.baseColor[1], s.baseColor[2], s.baseColor.Length > 3 ? s.baseColor[3] : 1f)
                : Color.white;
            m.SetColor("_BaseColor", c);
            var baseMap = Load<Texture2D>(s.baseMap);
            m.SetTexture("_BaseMap", baseMap);
            var tiling = s.tiling != null && s.tiling.Length == 2 ? new Vector2(s.tiling[0], s.tiling[1]) : Vector2.one;
            m.SetTextureScale("_BaseMap", tiling);

            var nor = Load<Texture2D>(s.normalMap);
            m.SetTexture("_BumpMap", nor);
            m.SetFloat("_BumpScale", s.normalStrength <= 0f ? 1f : s.normalStrength);

            var mask = Load<Texture2D>(s.maskMap);
            m.SetTexture("_MetallicGlossMap", mask);
            m.SetTexture("_OcclusionMap", mask);
            m.SetFloat("_OcclusionStrength", 1f);
            m.SetFloat("_Metallic", s.metallic);
            m.SetFloat("_Smoothness", mask != null ? 1f : s.smoothness);   // with a mask, smoothness comes from its alpha
            m.SetFloat("_SmoothnessTextureChannel", 0f);

            var e = s.emission != null && s.emission.Length >= 3 ? new Color(s.emission[0], s.emission[1], s.emission[2]) : Color.black;
            m.SetColor("_EmissionColor", e);
            m.globalIlluminationFlags = e.maxColorComponent > 0f ? MaterialGlobalIlluminationFlags.RealtimeEmissive : MaterialGlobalIlluminationFlags.EmissiveIsBlack;

            m.SetFloat("_Surface", s.transparent ? 1f : 0f);
            m.SetFloat("_Blend", 0f);
            m.SetFloat("_AlphaClip", s.alphaClip ? 1f : 0f);
            m.SetFloat("_Cutoff", 0.5f);
            m.SetFloat("_Cull", s.doubleSided || s.alphaClip ? 0f : 2f);
            m.SetFloat("_ReceiveShadows", 1f);
            m.enableInstancing = true;
            Keywords(m);
        }

        static void Keywords(Material m)
        {
            if (m.shader == Lit) BaseShaderGUI.SetMaterialKeywords(m, LitGUI.SetMaterialKeywords);
            else BaseShaderGUI.SetMaterialKeywords(m);
        }

        // ------------------------------------------------------------------------------------------ models

        static void ModelSetup(Dictionary<string, Material> made)
        {
            foreach (var path in Directory.GetFiles(Models, "*.fbx"))
            {
                var p = path.Replace('\\', '/');
                var asset = Path.GetFileNameWithoutExtension(p);
                if (!(AssetImporter.GetAtPath(p) is ModelImporter mi)) continue;
                mi.globalScale = 1f;
                mi.useFileScale = true;
                mi.bakeAxisConversion = true;
                mi.importCameras = false;
                mi.importLights = false;
                mi.importBlendShapes = false;
                mi.importVisibility = false;
                mi.isReadable = false;
                mi.meshCompression = ModelImporterMeshCompression.Off;
                mi.importNormals = ModelImporterNormals.Import;
                mi.importTangents = ModelImporterTangents.CalculateMikk;
                mi.materialImportMode = ModelImporterMaterialImportMode.ImportViaMaterialDescription;

                // point the FBX's materials at ours
                foreach (var kv in mi.GetExternalObjectMap())
                    if (kv.Key.type == typeof(Material)) mi.RemoveRemap(kv.Key);
                foreach (var kv in made)
                {
                    if (!kv.Key.StartsWith(asset + "/")) continue;
                    var name = kv.Key.Substring(asset.Length + 1);
                    mi.AddRemap(new AssetImporter.SourceAssetIdentifier(typeof(Material), name), kv.Value);
                }

                if (asset == "Girl")
                {
                    mi.animationType = ModelImporterAnimationType.Legacy;
                    mi.importAnimation = true;
                    mi.SaveAndReimport();                              // so the takes are known
                    var clips = new List<ModelImporterClipAnimation>();
                    foreach (var c in mi.defaultClipAnimations)
                    {
                        var clean = c.takeName.Contains("|") ? c.takeName.Substring(c.takeName.LastIndexOf('|') + 1) : c.takeName;
                        if (!Clips.Contains(clean)) continue;
                        c.name = clean;
                        bool loop = LoopingClips.Contains(clean);
                        c.loopTime = loop;
                        c.wrapMode = loop ? WrapMode.Loop : WrapMode.Once;
                        clips.Add(c);
                    }
                    if (clips.Count > 0) mi.clipAnimations = clips.ToArray();
                    else Debug.LogWarning("Moon Residence: no animation takes found in Girl.fbx");
                }
                else
                {
                    mi.animationType = ModelImporterAnimationType.None;
                    mi.importAnimation = false;
                }
                mi.SaveAndReimport();
            }
        }

        // ------------------------------------------------------------------------------------------ scene assets

        static Material MakeMat(string name, Shader shader, Action<Material> fill)
        {
            Folder(Materials + "/Scene");
            var path = Materials + "/Scene/" + name + ".mat";
            var m = AssetDatabase.LoadAssetAtPath<Material>(path);
            if (m == null)
            {
                m = new Material(shader) { name = name };
                AssetDatabase.CreateAsset(m, path);
            }
            else if (m.shader != shader) m.shader = shader;
            fill(m);
            EditorUtility.SetDirty(m);
            return m;
        }

        static MoonAssets AssetsSetup(Dictionary<string, Material> made)
        {
            Folder(Resources);
            var path = Resources + "/MoonAssets.asset";
            var a = AssetDatabase.LoadAssetAtPath<MoonAssets>(path);
            if (a == null)
            {
                a = ScriptableObject.CreateInstance<MoonAssets>();
                AssetDatabase.CreateAsset(a, path);
            }
            a.pod = AssetDatabase.LoadAssetAtPath<GameObject>(Models + "/Pod.fbx");
            a.rover = AssetDatabase.LoadAssetAtPath<GameObject>(Models + "/Rover.fbx");
            a.girl = AssetDatabase.LoadAssetAtPath<GameObject>(Models + "/Girl.fbx");
            a.apolloSite = AssetDatabase.LoadAssetAtPath<GameObject>(Models + "/ApolloSite.fbx");
            a.rocks = AssetDatabase.LoadAssetAtPath<GameObject>(Models + "/Rocks.fbx");
            a.iss = AssetDatabase.LoadAssetAtPath<GameObject>(Models + "/ISS.fbx");

            // the ground: the pod's regolith, plus large light and dark patches so the tiling never shows
            made.TryGetValue("Pod/MR_Regolith", out var regolith);
            a.terrain = MakeMat("Terrain", Lit, m =>
            {
                if (regolith != null) m.CopyPropertiesFromMaterial(regolith);
                m.SetTexture("_DetailAlbedoMap", AssetDatabase.LoadAssetAtPath<Texture2D>(Art + "/Textures/Terrain/regolith_macro.png"));
                m.SetTextureScale("_DetailAlbedoMap", Vector2.one / 160f);
                m.SetFloat("_DetailAlbedoMapScale", 1f);
                m.SetFloat("_DetailNormalMapScale", 0f);
                m.enableInstancing = false;
                Keywords(m);
                m.EnableKeyword("_DETAIL_MULX2");
            });

            a.skybox = MakeMat("Stars", Shader.Find("Skybox/Panoramic"), m =>
            {
                m.SetTexture("_MainTex", AssetDatabase.LoadAssetAtPath<Texture2D>(Generated + "/stars_4k.jpg"));
                m.SetFloat("_Mapping", 1f);
                m.SetFloat("_ImageType", 0f);
                m.SetFloat("_Exposure", 0.75f);
                m.SetFloat("_Rotation", 0f);
                m.DisableKeyword("_MAPPING_6_FRAMES_LAYOUT");
                m.EnableKeyword("_MAPPING_LATITUDE_LONGITUDE_LAYOUT");
            });

            a.moonGlobe = MakeMat("MoonGlobe", Lit, m =>
            {
                m.SetTexture("_BaseMap", AssetDatabase.LoadAssetAtPath<Texture2D>(Generated + "/moon_color_4k.jpg"));
                m.SetColor("_BaseColor", new Color(1.05f, 1.05f, 1.05f));
                m.SetTexture("_BumpMap", AssetDatabase.LoadAssetAtPath<Texture2D>(Generated + "/moon_normal_2k.png"));
                m.SetFloat("_BumpScale", 1.6f);
                m.SetFloat("_Smoothness", 0.05f);
                m.SetFloat("_Metallic", 0f);
                Keywords(m);
            });

            a.earth = MakeMat("Earth", Lit, m =>
            {
                var tex = AssetDatabase.LoadAssetAtPath<Texture2D>(Generated + "/earth_2k.jpg");
                m.SetTexture("_BaseMap", tex);
                m.SetFloat("_Smoothness", 0.45f);
                m.SetTexture("_EmissionMap", tex);
                m.SetColor("_EmissionColor", new Color(0.06f, 0.07f, 0.09f));
                m.globalIlluminationFlags = MaterialGlobalIlluminationFlags.RealtimeEmissive;
                Keywords(m);
            });

            // the Orbit scene (ISS): Earth up close, stars on a turning sphere, and the glow of the atmosphere
            a.earthOrbit = MakeMat("EarthOrbit", Lit, m =>
            {
                var tex = AssetDatabase.LoadAssetAtPath<Texture2D>(Generated + "/earth_4k.jpg");
                m.SetTexture("_BaseMap", tex);
                m.SetColor("_BaseColor", new Color(1.08f, 1.08f, 1.1f));
                m.SetFloat("_Smoothness", 0.35f);
                m.SetFloat("_Metallic", 0f);
                m.SetTexture("_EmissionMap", tex);
                m.SetColor("_EmissionColor", new Color(0.012f, 0.014f, 0.02f));   // a faint night side
                m.globalIlluminationFlags = MaterialGlobalIlluminationFlags.RealtimeEmissive;
                Keywords(m);
            });

            a.starSphere = MakeMat("StarSphere", Shader.Find("Universal Render Pipeline/Unlit"), m =>
            {
                m.SetTexture("_BaseMap", AssetDatabase.LoadAssetAtPath<Texture2D>(Generated + "/stars_4k.jpg"));
                m.SetColor("_BaseColor", new Color(0.75f, 0.75f, 0.75f));
                m.SetFloat("_Cull", 1f);                                   // seen from inside: cull the front faces
                Keywords(m);
            });

            a.atmosphere = MakeMat("Atmosphere", Shader.Find("Universal Render Pipeline/Particles/Unlit"), m =>
            {
                m.SetColor("_BaseColor", new Color(1.4f, 1.4f, 1.6f, 1f));  // the ring's vertex colours do the rest
                m.SetFloat("_Surface", 1f);
                m.SetFloat("_Blend", 2f);                                  // additive
                Keywords(m);
            });

            a.marker = MakeMat("Marker", Shader.Find("Universal Render Pipeline/Unlit"), m =>
            {
                m.SetColor("_BaseColor", new Color(1.5f, 1.2f, 3.2f));    // HDR: blooms softly
                Keywords(m);
            });

            a.dust = MakeMat("Dust", Shader.Find("Universal Render Pipeline/Particles/Unlit"), m =>
            {
                m.SetTexture("_BaseMap", AssetDatabase.LoadAssetAtPath<Texture2D>(Art + "/Textures/Fx/fx_soft_dot.png"));
                m.SetColor("_BaseColor", new Color(0.7f, 0.68f, 0.64f, 0.7f));
                m.SetFloat("_Surface", 1f);
                m.SetFloat("_Blend", 0f);
                Keywords(m);
            });

            EditorUtility.SetDirty(a);
            AssetDatabase.SaveAssets();
            return a;
        }

        // ------------------------------------------------------------------------------------------ UI

        static void UiSetup()
        {
            var path = Resources + "/MoonPanelSettings.asset";
            var ps = AssetDatabase.LoadAssetAtPath<PanelSettings>(path);
            if (ps == null)
            {
                ps = ScriptableObject.CreateInstance<PanelSettings>();
                AssetDatabase.CreateAsset(ps, path);
            }
            ps.themeStyleSheet = AssetDatabase.LoadAssetAtPath<ThemeStyleSheet>(Resources + "/MoonTheme.tss");
            ps.scaleMode = PanelScaleMode.ScaleWithScreenSize;
            ps.referenceResolution = new Vector2Int(1080, 1920);
            ps.screenMatchMode = PanelScreenMatchMode.MatchWidthOrHeight;
            ps.match = 0.5f;
            ps.sortingOrder = 10;
            EditorUtility.SetDirty(ps);
        }

        // ------------------------------------------------------------------------------------------ scenes

        static void SceneSetup()
        {
            Folder(Scenes);
            if (!Application.isBatchMode && !EditorSceneManager.SaveCurrentModifiedScenesIfUserWantsTo()) return;
            MakeScene("World", typeof(WorldDirector));
            MakeScene("Orbit", typeof(OrbitDirector));
            MakeScene("Globe", typeof(GlobeDirector));
            EditorBuildSettings.scenes = new[]
            {
                new EditorBuildSettingsScene(Scenes + "/Globe.unity", true),
                new EditorBuildSettingsScene(Scenes + "/World.unity", true),
                new EditorBuildSettingsScene(Scenes + "/Orbit.unity", true),
            };
        }

        static void MakeScene(string name, Type director)
        {
            var scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
            new GameObject(name + " Director", director);
            RenderSettings.skybox = MoonAssets.Load() ? MoonAssets.Load().skybox : null;
            RenderSettings.ambientMode = AmbientMode.Flat;
            RenderSettings.ambientLight = new Color(0.1f, 0.1f, 0.11f);
            EditorSceneManager.SaveScene(scene, Scenes + "/" + name + ".unity");
        }
    }
}
