using System;
using System.IO;
using System.Linq;
using UnityEditor;
using UnityEditor.Build.Reporting;
using UnityEngine;

namespace MoonResidence.EditorTools
{
    /// <summary>
    /// Builds the iPhone version: an Xcode project in MoonResidenceUnity/Builds/iOS.
    /// Menu: Moon Residence > Build for iPhone.
    /// Command line (macOS):
    ///   Unity -batchmode -projectPath MoonResidenceUnity -buildTarget iOS -executeMethod MoonResidence.EditorTools.MoonBuild.BatchIOS -logFile -
    /// Set MR_APPLE_TEAM to your Apple developer team ID to sign automatically.
    /// </summary>
    public static class MoonBuild
    {
        public const string IOSPath = "Builds/iOS";

        [MenuItem("Moon Residence/Build for iPhone", priority = 40)]
        static void IOSMenu()
        {
            if (BuildIOS()) EditorUtility.RevealInFinder(Path.GetFullPath(IOSPath));
        }

        public static void BatchIOS()
        {
            bool ok;
            try { ok = BuildIOS(); }
            catch (Exception e) { Debug.LogException(e); ok = false; }
            EditorApplication.Exit(ok ? 0 : 1);
        }

        static bool BuildIOS()
        {
            MoonSetup.Run();
            if (EditorUserBuildSettings.activeBuildTarget != BuildTarget.iOS)
                EditorUserBuildSettings.SwitchActiveBuildTarget(BuildTargetGroup.iOS, BuildTarget.iOS);

            PlayerSettings.iOS.appleEnableAutomaticSigning = true;
            var team = Environment.GetEnvironmentVariable("MR_APPLE_TEAM");
            if (!string.IsNullOrEmpty(team)) PlayerSettings.iOS.appleDeveloperTeamID = team;

            var scenes = EditorBuildSettings.scenes.Where(s => s.enabled).Select(s => s.path).ToArray();
            if (scenes.Length == 0)
            {
                Debug.LogError("Moon Residence: no scenes in the build. Run Moon Residence > Set Up Project.");
                return false;
            }
            var report = BuildPipeline.BuildPlayer(new BuildPlayerOptions
            {
                scenes = scenes,
                locationPathName = IOSPath,
                target = BuildTarget.iOS,
                options = BuildOptions.None,
            });
            var s = report.summary;
            Debug.Log($"Moon Residence: iOS build {s.result} in {s.totalTime.TotalMinutes:0.0} min, {s.totalErrors} errors -> {Path.GetFullPath(IOSPath)}");
            if (s.result != BuildResult.Succeeded)
                foreach (var step in report.steps)
                    foreach (var m in step.messages)
                        if (m.type == LogType.Error || m.type == LogType.Exception)
                            Debug.Log($"Moon Residence: build error in '{step.name}': {m.content}");
            return s.result == BuildResult.Succeeded;
        }
    }
}
