using System.Collections;
using UnityEngine;
using UnityEngine.SceneManagement;
using UnityEngine.UIElements;

namespace MoonResidence
{
    public enum Stage { Globe, Pod, Drive, Museum, Orbit }

    /// <summary>
    /// Lives for the whole session (created before the first scene loads): owns the HUD, the input,
    /// and moving between the scenes: Globe (the Moon from space), World (pod, surface, Apollo 11) and Orbit (the ISS).
    /// </summary>
    public class Game : MonoBehaviour
    {
        public const string GlobeScene = "Globe";
        public const string WorldScene = "World";
        public const string OrbitScene = "Orbit";

        public static Game I { get; private set; }
        public Hud Hud { get; private set; }
        public TouchInput Touch { get; private set; }
        public Stage Stage { get; set; } = Stage.Globe;

        bool switching;

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.BeforeSceneLoad)]
        static void Boot()
        {
            if (I != null) return;
            Application.targetFrameRate = 60;
            QualitySettings.vSyncCount = 0;
            var go = new GameObject("Game");
            go.SetActive(false);                       // give UIDocument its settings before it wakes
            DontDestroyOnLoad(go);
            var doc = go.AddComponent<UIDocument>();
            doc.panelSettings = Resources.Load<PanelSettings>("MoonPanelSettings");
            if (doc.panelSettings == null)
            {
                Debug.LogWarning("Moon Residence: run 'Moon Residence > Set Up Project' to create the UI settings.");
                var ps = ScriptableObject.CreateInstance<PanelSettings>();
                ps.scaleMode = PanelScaleMode.ScaleWithScreenSize;
                ps.referenceResolution = new Vector2Int(1080, 1920);
                ps.match = 0.5f;
                doc.panelSettings = ps;
            }
            I = go.AddComponent<Game>();
            I.Touch = go.AddComponent<TouchInput>();
            I.Hud = go.AddComponent<Hud>();
            go.SetActive(true);
            var active = SceneManager.GetActiveScene().name;
            I.Stage = active == WorldScene ? Stage.Pod : active == OrbitScene ? Stage.Orbit : Stage.Globe;
        }

        void Start()
        {
            Touch.IsOverUI = Hud.IsOverUI;
        }

        /// <summary>Fade out, change stage (loading the other scene if needed), fade back in.</summary>
        public void Go(Stage to, System.Action whileDark = null)
        {
            if (!switching) StartCoroutine(GoRoutine(to, whileDark));
        }

        IEnumerator GoRoutine(Stage to, System.Action whileDark)
        {
            switching = true;
            yield return Hud.Fade(1f, 0.45f);
            Stage = to;
            string scene = to == Stage.Globe ? GlobeScene : to == Stage.Orbit ? OrbitScene : WorldScene;
            if (SceneManager.GetActiveScene().name != scene)
            {
                Hud.ClearAll();
                var op = SceneManager.LoadSceneAsync(scene);
                while (!op.isDone) yield return null;
                yield return null;
            }
            whileDark?.Invoke();
            yield return new WaitForSeconds(0.1f);
            yield return Hud.Fade(0f, 0.6f);
            switching = false;
        }

        public bool Switching => switching;
    }
}
