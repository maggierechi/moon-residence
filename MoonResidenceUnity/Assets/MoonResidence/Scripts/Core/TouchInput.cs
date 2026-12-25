using System;
using UnityEngine;

namespace MoonResidence
{
    /// <summary>
    /// One place that turns fingers (and the mouse, in the editor) into gestures:
    /// a one-finger drag, a two-finger pinch, and a tap. Gestures that start on the UI are ignored.
    /// Drag is in screen heights, so it feels the same on every phone.
    /// </summary>
    public class TouchInput : MonoBehaviour
    {
        public static TouchInput I { get; private set; }

        public Vector2 Drag { get; private set; }       // this frame, in screen heights
        public float Pinch { get; private set; } = 1f;  // this frame's zoom ratio (> 1 = fingers apart)
        public bool Tapped { get; private set; }
        public Vector2 TapPosition { get; private set; } // screen pixels, origin bottom-left
        public bool Busy { get; private set; }           // a finger is down on the world

        public Func<Vector2, bool> IsOverUI;             // set by the HUD

        const float TapSlop = 14f;
        const float TapTime = 0.35f;

        bool uiCaptured, moved;
        float downTime;
        Vector2 downPos, lastMouse;
        float lastPinchDist;

        void Awake() => I = this;

        void Update()
        {
            Drag = Vector2.zero;
            Pinch = 1f;
            Tapped = false;
            if (Input.touchCount > 0) Touches();
            else Mouse();
        }

        void Touches()
        {
            float h = Mathf.Max(1, Screen.height);
            var t0 = Input.GetTouch(0);
            if (t0.phase == TouchPhase.Began && Input.touchCount == 1)
            {
                uiCaptured = IsOverUI != null && IsOverUI(t0.position);
                moved = false;
                downTime = Time.unscaledTime;
                downPos = t0.position;
            }
            if (uiCaptured)
            {
                Busy = false;
                return;
            }
            Busy = true;
            if (Input.touchCount >= 2)
            {
                moved = true;
                var t1 = Input.GetTouch(1);
                float d = Vector2.Distance(t0.position, t1.position);
                if (t1.phase == TouchPhase.Began || lastPinchDist <= 0f) lastPinchDist = d;
                Pinch = d / Mathf.Max(1f, lastPinchDist);
                lastPinchDist = d;
                return;
            }
            lastPinchDist = 0f;
            if (t0.phase == TouchPhase.Moved)
            {
                if ((t0.position - downPos).magnitude > TapSlop) moved = true;
                if (moved) Drag = t0.deltaPosition / h;
            }
            if (t0.phase == TouchPhase.Ended)
            {
                Busy = false;
                if (!moved && Time.unscaledTime - downTime < TapTime)
                {
                    Tapped = true;
                    TapPosition = t0.position;
                }
            }
        }

        void Mouse()
        {
            float h = Mathf.Max(1, Screen.height);
            Vector2 m = Input.mousePosition;
            if (Input.GetMouseButtonDown(0))
            {
                uiCaptured = IsOverUI != null && IsOverUI(m);
                moved = false;
                downTime = Time.unscaledTime;
                downPos = m;
                lastMouse = m;
            }
            if (!uiCaptured && Input.GetMouseButton(0))
            {
                Busy = true;
                if ((m - downPos).magnitude > TapSlop) moved = true;
                if (moved) Drag = (m - lastMouse) / h;
            }
            if (Input.GetMouseButtonUp(0))
            {
                Busy = false;
                if (!uiCaptured && !moved && Time.unscaledTime - downTime < TapTime)
                {
                    Tapped = true;
                    TapPosition = m;
                }
                uiCaptured = false;
            }
            lastMouse = m;
            float wheel = Input.mouseScrollDelta.y;
            if (Mathf.Abs(wheel) > 0.01f && !(IsOverUI != null && IsOverUI(m))) Pinch = Mathf.Pow(1.1f, wheel);
        }
    }
}
