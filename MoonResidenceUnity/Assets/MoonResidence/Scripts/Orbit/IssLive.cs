using System;
using System.Collections;
using UnityEngine;
using UnityEngine.Networking;

namespace MoonResidence
{
    /// <summary>
    /// Opens NASA's official live video from the ISS (in the YouTube app or the browser).
    /// YouTube live links change over time, so the current one is read from MoonResidenceUnity/Config/iss_live.json
    /// in the repository; the link built in here is only used until that file has been read.
    /// </summary>
    public static class IssLive
    {
        const string ConfigUrl = "https://raw.githubusercontent.com/maggierechi/moon-residence/claude/unity-prototype/MoonResidenceUnity/Config/iss_live.json";
        const string BuiltIn = "https://www.youtube.com/watch?v=SShrBysrn5s";
        const string Fallback = "https://www.nasa.gov/live/";
        const string CacheKey = "iss_live_url";

        [Serializable] class Config { public string url, fallback; }

        static bool fetched;

        public static string Url
        {
            get
            {
                var cached = PlayerPrefs.GetString(CacheKey, "");
                return string.IsNullOrEmpty(cached) ? BuiltIn : cached;
            }
        }

        /// <summary>Refresh the link in the background (once per launch).</summary>
        public static IEnumerator Refresh()
        {
            if (fetched) yield break;
            fetched = true;
            using (var req = UnityWebRequest.Get(ConfigUrl))
            {
                req.timeout = 8;
                yield return req.SendWebRequest();
                if (req.result != UnityWebRequest.Result.Success) yield break;
                Config c = null;
                try { c = JsonUtility.FromJson<Config>(req.downloadHandler.text); }
                catch (Exception e) { Debug.LogWarning("Moon Residence: iss_live.json unreadable: " + e.Message); }
                if (c == null) yield break;
                string url = !string.IsNullOrEmpty(c.url) ? c.url : !string.IsNullOrEmpty(c.fallback) ? c.fallback : Fallback;
                if (url.StartsWith("https://")) { PlayerPrefs.SetString(CacheKey, url); PlayerPrefs.Save(); }
            }
        }

        public static void Open() => Application.OpenURL(Url);
    }
}
