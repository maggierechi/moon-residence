using System;
using UnityEngine;

namespace MoonResidence
{
    /// <summary>
    /// One camera that orbits a moving focus point. Drag to look around, pinch to zoom.
    /// A constraint function keeps it where it should be (inside the pod walls, above the ground).
    /// When Follow is set, the camera drifts back behind the target's heading after you let go.
    /// </summary>
    public class CameraRig : MonoBehaviour
    {
        public Func<Vector3> Focus = () => Vector3.zero;
        public Func<Vector3, Vector3, Vector3> Constrain;   // (focus, wanted camera position) -> allowed position
        public Func<float> Follow;                           // heading (yaw) to settle behind, or null

        public float yaw, pitch = 15f, distance = 3f;
        public float minPitch = -10f, maxPitch = 70f, minDistance = 1.2f, maxDistance = 6f;
        public float dragSpeed = 220f, followDelay = 1.6f, followRate = 1.6f, smooth = 10f;

        float idle;
        Vector3 focusSmoothed;
        bool snapped;
        Camera cam;

        public Camera Cam => cam ? cam : cam = GetComponent<Camera>();

        public void Snap()
        {
            snapped = false;
            LateUpdate();
        }

        public void Set(float yawDeg, float pitchDeg, float dist)
        {
            yaw = yawDeg;
            pitch = pitchDeg;
            distance = dist;
        }

        void LateUpdate()
        {
            var input = Game.I != null ? Game.I.Touch : null;
            float dt = Time.deltaTime;
            if (input != null && !Game.I.Switching)
            {
                if (input.Drag != Vector2.zero)
                {
                    yaw -= input.Drag.x * dragSpeed;          // the scene follows your finger
                    pitch = Mathf.Clamp(pitch - input.Drag.y * dragSpeed * 0.6f, minPitch, maxPitch);
                    idle = 0f;
                }
                if (input.Pinch != 1f)
                {
                    distance = Mathf.Clamp(distance / input.Pinch, minDistance, maxDistance);
                    idle = 0f;
                }
            }
            idle += dt;
            if (Follow != null && idle > followDelay && (input == null || !input.Busy))
                yaw = Mathf.LerpAngle(yaw, Follow(), Damp.K(followRate, dt));

            var f = Focus();
            focusSmoothed = snapped ? Vector3.Lerp(focusSmoothed, f, Damp.K(smooth, dt)) : f;
            var rot = Quaternion.Euler(pitch, yaw, 0f);
            var want = focusSmoothed - rot * Vector3.forward * distance;
            if (Constrain != null) want = Constrain(focusSmoothed, want);
            transform.position = snapped ? Vector3.Lerp(transform.position, want, Damp.K(smooth * 1.5f, dt)) : want;
            transform.rotation = Quaternion.LookRotation(focusSmoothed - transform.position, Vector3.up);
            snapped = true;
        }
    }
}
