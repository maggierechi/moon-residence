# Instructions for Claude: build Moon Residence on this Mac and install it on the iPhone

The person you're helping doesn't know Unity. Do as much as you can yourself, and tell them in plain words whenever they must click or sign in. Their iPhone is plugged into this Mac by cable.

## Context

- The repo is `maggierechi/moon-residence`. The Unity version is on branch `claude/unity-prototype`, in the folder `MoonResidenceUnity/` (Unity 6.3 LTS, 6000.3.x, URP). Make sure that branch is checked out; if there are local changes, ask before discarding anything.
- On first open, `Assets/MoonResidence/Editor/MoonSetup.cs` sets up the render pipeline, materials, scenes and player settings (bundle id `com.moonresidence.app`).
- `Assets/MoonResidence/Editor/MoonBuild.cs` builds the iPhone Xcode project into `MoonResidenceUnity/Builds/iOS`:

  ```bash
  "<Unity>" -batchmode -projectPath MoonResidenceUnity -buildTarget iOS -executeMethod MoonResidence.EditorTools.MoonBuild.BatchIOS -logFile -
  ```

  Set the environment variable `MR_APPLE_TEAM` to their Apple team ID if you can find it (Xcode accounts, or `security find-identity -v -p codesigning`).
- This code has only been compile-checked against reference assemblies; it has never run in a real Unity editor. If Unity reports compile or import errors, fix them, commit with a clear message, and push to `claude/unity-prototype`.

## Steps

1. **Check the tools.**
   - Xcode: `xcode-select -p`.
   - Unity Hub: `/Applications/Unity Hub.app`.
   - A Unity 6000.3.x editor with iOS Build Support: `/Applications/Unity/Hub/Editor/*/`.

   If Unity Hub is missing, ask them to install it from unity.com/download and sign in. Only they can sign in and accept the free Personal licence.

   If the editor is missing, install it with the Hub command line:

   ```bash
   "/Applications/Unity Hub.app/Contents/MacOS/Unity Hub" -- --headless install --version <6000.3.x> --module ios
   ```

   Find the latest 6000.3 release with `-- --headless editors --releases`. If that doesn't work, ask them to install it in Unity Hub with **iOS Build Support** ticked.

2. **Build the Xcode project.** Run the batch build above. The first import takes 5 to 15 minutes. Read the log and fix any errors.

3. **Build the app and install it on the iPhone.**

   ```bash
   xcodebuild -project MoonResidenceUnity/Builds/iOS/Unity-iPhone.xcodeproj -scheme Unity-iPhone -configuration Release -destination 'generic/platform=iOS' -allowProvisioningUpdates DEVELOPMENT_TEAM=<team> -derivedDataPath MoonResidenceUnity/Builds/DerivedData build
   ```

   Then find the phone with `xcrun devicectl list devices` and install the app with `xcrun devicectl device install app --device <id> <path to Unity-iPhone.app>`.

   If signing fails because no team is set up, open the project in Xcode for them (`open MoonResidenceUnity/Builds/iOS/Unity-iPhone.xcodeproj`). Tell them exactly where to pick their Apple ID: the **Unity-iPhone** target, **Signing & Capabilities**, **Team**. Then retry.

4. **Finish.** Tell them when the app is on the phone, and walk them through any prompt the phone shows:
   - **Trust This Computer**;
   - **Developer Mode** (Settings → Privacy & Security);
   - trusting the developer (Settings → General → VPN & Device Management).

## No room for Unity on the Mac: build in the cloud

The workflow `.github/workflows/unity-ios.yml` runs Unity on GitHub's computers on every push to `claude/unity-prototype` that touches `MoonResidenceUnity/`. It needs the repository secrets `UNITY_EMAIL` and `UNITY_PASSWORD`: a Unity account, because Unity has to sign in to build without a screen. An account made with Google sign-in gets a password through "Forgot your password?" on id.unity.com. Optional: `UNITY_LICENSE`, the contents of a Unity licence file (on a Mac with Unity Hub signed in: `~/Library/Unity/licenses/UnityEntitlementLicense.xml`, or the older `/Library/Application Support/Unity/Unity_lic.ulf`).

When the run succeeds, download the artifact **MoonResidence-iOS-Xcode** from the run's page, unzip it, open `Unity-iPhone.xcodeproj` in Xcode, and continue with step 3 above (Team, iPhone, Run). If it fails, the run's "Unity log" annotation and the `unity-logs` artifact show Unity's errors.
