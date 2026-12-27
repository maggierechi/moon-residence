using System;
using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.UIElements;

namespace MoonResidence
{
    /// <summary>
    /// The on-screen interface, built with UI Toolkit from code and styled by Resources/MoonUI.uss:
    /// title, hint card, action buttons, exhibit card, driving controls, museum bar and the fade.
    /// </summary>
    public class Hud : MonoBehaviour
    {
        public struct Action
        {
            public string Label;
            public System.Action OnTap;
            public bool Primary;
            public Action(string label, System.Action onTap, bool primary = false) { Label = label; OnTap = onTap; Primary = primary; }
        }

        VisualElement root, safe, title, hint, actions, info, drive, museum, orbit, fade;
        Label hintText, infoTitle, infoSubtitle, infoBody, driveDistance, driveSpeed, museumCount, driveHelp, orbitWhere, orbitStats;
        Button titleGo, titleIss, autopilotBtn, parkBtn, museumBack, infoClose, orbitLive, orbitView, orbitBack;
        Joystick joystick;
        System.Action onTitleGo, onTitleIss, onInfoClose, onAutopilot, onPark, onMuseumBack, onOrbitLive, onOrbitView, onOrbitBack;
        Rect lastSafe;

        public Vector2 JoystickValue => joystick != null ? joystick.Value : Vector2.zero;

        void OnEnable()
        {
            var doc = GetComponent<UIDocument>();
            root = doc.rootVisualElement;
            root.Clear();
            var css = Resources.Load<StyleSheet>("MoonUI");
            if (css != null) root.styleSheets.Add(css);
            root.AddToClassList("mr-root");
            root.pickingMode = PickingMode.Ignore;

            safe = Box(root, "mr-safe");
            BuildTitle();
            BuildHint();
            BuildActions();
            BuildDrive();
            BuildMuseum();
            BuildOrbit();
            BuildInfo();
            fade = Box(root, "mr-fade");
            fade.style.opacity = 0f;
            ClearAll();
        }

        static VisualElement Box(VisualElement parent, string cls, bool hit = false)
        {
            var v = new VisualElement();
            v.AddToClassList(cls);
            v.pickingMode = hit ? PickingMode.Position : PickingMode.Ignore;
            if (hit) v.AddToClassList("hit");
            parent.Add(v);
            return v;
        }

        static Label Text(VisualElement parent, string cls, string text = "")
        {
            var l = new Label(text);
            l.AddToClassList(cls);
            l.pickingMode = PickingMode.Ignore;
            parent.Add(l);
            return l;
        }

        static Button Btn(VisualElement parent, string text, System.Action onClick, bool primary)
        {
            var b = new Button(() => onClick?.Invoke()) { text = text };
            b.AddToClassList("mr-button");
            b.AddToClassList("hit");
            if (primary) b.AddToClassList("mr-primary");
            parent.Add(b);
            return b;
        }

        void BuildTitle()
        {
            title = Box(safe, "mr-title");
            Text(title, "mr-title-big", "MOON RESIDENCE");
            Text(title, "mr-title-small", "Your home in the Sea of Tranquility");
            var spacer = Box(title, "mr-grow");
            titleGo = Btn(title, "Go home", () => onTitleGo?.Invoke(), true);
            titleGo.AddToClassList("mr-wide");
            titleIss = Btn(title, "Visit the ISS", () => onTitleIss?.Invoke(), false);
            titleIss.AddToClassList("mr-wide");
            Text(title, "mr-title-hint", "Drag to spin the Moon · tap your pod");
        }

        void BuildHint()
        {
            hint = Box(safe, "mr-hint", true);
            hint.AddToClassList("mr-card");
            hintText = Text(hint, "mr-hint-text");
        }

        void BuildActions()
        {
            actions = Box(safe, "mr-actions");
        }

        void BuildDrive()
        {
            drive = Box(safe, "mr-drive");
            var top = Box(drive, "mr-drive-top", true);
            top.AddToClassList("mr-card");
            driveDistance = Text(top, "mr-stat-big", "");
            driveSpeed = Text(top, "mr-stat-small", "");
            driveHelp = Text(drive, "mr-drive-help", "Steer with the stick · drag the view to look around");
            var bottom = Box(drive, "mr-drive-bottom");
            joystick = new Joystick();
            joystick.AddToClassList("hit");
            bottom.Add(joystick);
            Box(bottom, "mr-grow");
            var col = Box(bottom, "mr-drive-buttons");
            autopilotBtn = Btn(col, "Autopilot", () => onAutopilot?.Invoke(), false);
            parkBtn = Btn(col, "Park and explore", () => onPark?.Invoke(), true);
        }

        void BuildMuseum()
        {
            museum = Box(safe, "mr-museum");
            var top = Box(museum, "mr-drive-top", true);
            top.AddToClassList("mr-card");
            Text(top, "mr-stat-small", "TRANQUILITY BASE");
            museumCount = Text(top, "mr-stat-big", "");
            Box(museum, "mr-grow");
            var row = Box(museum, "mr-actions-row");
            museumBack = Btn(row, "Back to orbit", () => onMuseumBack?.Invoke(), false);
        }

        void BuildOrbit()
        {
            orbit = Box(safe, "mr-orbit");
            var top = Box(orbit, "mr-drive-top", true);
            top.AddToClassList("mr-card");
            Text(top, "mr-stat-small", "INTERNATIONAL SPACE STATION");
            orbitWhere = Text(top, "mr-stat-big", "");
            orbitStats = Text(top, "mr-stat-small", "");
            Text(orbit, "mr-drive-help", "Drag to look around · pinch to zoom out to the whole station");
            Box(orbit, "mr-grow");
            var row1 = Box(orbit, "mr-orbit-row");
            orbitLive = Btn(row1, "Watch live from the ISS", () => onOrbitLive?.Invoke(), true);
            var row2 = Box(orbit, "mr-actions-row");
            orbitView = Btn(row2, "Watch from space", () => onOrbitView?.Invoke(), false);
            orbitBack = Btn(row2, "Back to the Moon", () => onOrbitBack?.Invoke(), false);
        }

        void BuildInfo()
        {
            info = Box(safe, "mr-info", true);
            info.AddToClassList("mr-card");
            infoTitle = Text(info, "mr-info-title");
            infoSubtitle = Text(info, "mr-info-subtitle");
            var scroll = new ScrollView(ScrollViewMode.Vertical);
            scroll.AddToClassList("mr-info-scroll");
            info.Add(scroll);
            infoBody = Text(scroll, "mr-info-body");
            infoBody.enableRichText = false;
            infoClose = Btn(info, "Close", () => onInfoClose?.Invoke(), true);
        }

        void Update()
        {
            // keep everything inside the notch / home-indicator safe area
            var s = Screen.safeArea;
            if (s != lastSafe && root?.panel != null)
            {
                lastSafe = s;
                var tl = RuntimePanelUtils.ScreenToPanel(root.panel, new Vector2(s.xMin, Screen.height - s.yMax));
                var br = RuntimePanelUtils.ScreenToPanel(root.panel, new Vector2(s.xMax, Screen.height - s.yMin));
                var full = RuntimePanelUtils.ScreenToPanel(root.panel, new Vector2(Screen.width, Screen.height));
                safe.style.left = tl.x;
                safe.style.top = tl.y;
                safe.style.right = full.x - br.x;
                safe.style.bottom = full.y - br.y;
            }
        }

        // ------------------------------------------------------------ API used by the scene directors

        public bool IsOverUI(Vector2 screenPos)
        {
            if (root?.panel == null) return false;
            var p = RuntimePanelUtils.ScreenToPanel(root.panel, new Vector2(screenPos.x, Screen.height - screenPos.y));
            for (var e = root.panel.Pick(p); e != null; e = e.parent)
                if (e.ClassListContains("hit")) return e.resolvedStyle.display != DisplayStyle.None;
            return false;
        }

        static void Show(VisualElement v, bool on) => v.style.display = on ? DisplayStyle.Flex : DisplayStyle.None;

        public void ClearAll()
        {
            Show(title, false); Show(hint, false); Show(info, false); Show(drive, false); Show(museum, false); Show(orbit, false); OrbitOpen = false;
            actions.Clear();
        }

        public void Title(bool show, System.Action onGo = null, System.Action onIss = null)
        {
            onTitleGo = onGo;
            onTitleIss = onIss;
            Show(titleIss, onIss != null);
            Show(title, show);
        }

        public void Hint(string text)
        {
            Show(hint, !string.IsNullOrEmpty(text));
            hintText.text = text ?? "";
        }

        public void Actions(IList<Action> list)
        {
            actions.Clear();
            if (list == null) return;
            foreach (var a in list) Btn(actions, a.Label, a.OnTap, a.Primary);
        }

        public void Info(ExhibitInfo e, System.Action onClose)
        {
            onInfoClose = onClose;
            if (e == null) { Show(info, false); return; }
            infoTitle.text = e.Title;
            infoSubtitle.text = e.Subtitle;
            infoBody.text = e.Body;
            Show(info, true);
        }

        public bool InfoOpen => info.resolvedStyle.display != DisplayStyle.None;

        public void Drive(bool show, System.Action onAutopilot = null, System.Action onPark = null)
        {
            this.onAutopilot = onAutopilot;
            this.onPark = onPark;
            Show(drive, show);
        }

        public void UpdateDrive(float metres, float kmh, bool autopilot, bool arrived)
        {
            driveDistance.text = arrived ? "You made it!" : metres > 1000 ? $"{metres / 1000f:0.0} km to Tranquility Base" : $"{metres:0} m to Tranquility Base";
            driveSpeed.text = $"{kmh:0} km/h";
            autopilotBtn.text = autopilot ? "Autopilot on" : "Autopilot";
            autopilotBtn.EnableInClassList("mr-on", autopilot);
            Show(parkBtn, arrived);
            Show(driveHelp, !arrived);
        }

        public void Museum(bool show, System.Action onBack = null)
        {
            onMuseumBack = onBack;
            Show(museum, show);
        }

        public void UpdateMuseum(int found, int total)
        {
            museumCount.text = found >= total ? $"All {total} discovered!" : $"Discovered {found} of {total} · tap the glowing markers";
        }

        public void Orbit(bool show, System.Action onLive = null, System.Action onView = null, System.Action onBack = null)
        {
            onOrbitLive = onLive;
            onOrbitView = onView;
            onOrbitBack = onBack;
            OrbitOpen = show;
            Show(orbit, show);
        }

        public bool OrbitOpen { get; private set; }

        public void UpdateOrbit(string where, string stats, bool fromSpace)
        {
            orbitWhere.text = where;
            orbitStats.text = stats;
            orbitView.text = fromSpace ? "Ride along" : "Watch from space";
        }

        public IEnumerator Fade(float to, float seconds)
        {
            fade.pickingMode = to > 0.5f ? PickingMode.Position : PickingMode.Ignore;
            float from = fade.resolvedStyle.opacity;
            for (float t = 0; t < seconds; t += Time.unscaledDeltaTime)
            {
                fade.style.opacity = Mathf.Lerp(from, to, Mathf.SmoothStep(0, 1, t / seconds));
                yield return null;
            }
            fade.style.opacity = to;
        }
    }

    /// <summary>A thumb stick: drag inside the ring; Value is -1..1 on both axes (up is +y).</summary>
    public class Joystick : VisualElement
    {
        public Vector2 Value { get; private set; }
        readonly VisualElement knob;
        int pointer = -1;

        public Joystick()
        {
            AddToClassList("mr-stick");
            knob = new VisualElement();
            knob.AddToClassList("mr-stick-knob");
            knob.pickingMode = PickingMode.Ignore;
            Add(knob);
            RegisterCallback<PointerDownEvent>(e => { pointer = e.pointerId; this.CapturePointer(pointer); Move(e.localPosition); e.StopPropagation(); });
            RegisterCallback<PointerMoveEvent>(e => { if (e.pointerId == pointer) Move(e.localPosition); });
            RegisterCallback<PointerUpEvent>(e => Release(e.pointerId));
            RegisterCallback<PointerCancelEvent>(e => Release(e.pointerId));
        }

        void Move(Vector3 local)
        {
            float r = resolvedStyle.width * 0.5f;
            if (r <= 1f) return;
            var d = new Vector2(local.x - r, local.y - r) / (r * 0.8f);
            d = Vector2.ClampMagnitude(d, 1f);
            Value = new Vector2(d.x, -d.y);
            knob.style.translate = new Translate(d.x * r * 0.8f, d.y * r * 0.8f);
        }

        void Release(int id)
        {
            if (id != pointer) return;
            if (this.HasPointerCapture(pointer)) this.ReleasePointer(pointer);
            pointer = -1;
            Value = Vector2.zero;
            knob.style.translate = new Translate(0, 0);
        }
    }
}
