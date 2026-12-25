using System;
using System.Collections;
using System.Collections.Generic;
using UnityEngine;

namespace MoonResidence
{
    /// <summary>
    /// The resident: the blonde girl from Girl.fbx with her legacy animation clips
    /// (Idle, Walk, Sit, Drive, Grab, PutOnHelmet, Wave) and the props on her bones
    /// (Helmet on the head, Backpack on the chest, HandKeys in the right hand).
    /// </summary>
    public class Avatar : MonoBehaviour
    {
        public float walkSpeed = 1.15f;
        public Func<Vector3, float> Ground = _ => 0f;

        Animation anim;
        GameObject helmet, backpack, keys;
        Coroutine walking;
        string current;

        public static Avatar Spawn(GameObject prefab, Vector3 pos, float yawDeg)
        {
            var model = Instantiate(prefab);
            model.name = "Girl model";
            model.transform.position = Vector3.zero;
            model.transform.rotation = Quaternion.identity;
            var front = Find.Child(model.transform, "ANCHOR_front");
            var fwd = front != null ? front.position - model.transform.position : Vector3.forward;
            var rig = Rig.Wrap(model, fwd, "Girl");
            var av = rig.gameObject.AddComponent<Avatar>();
            av.anim = model.GetComponentInChildren<Animation>();
            if (av.anim == null) Debug.LogWarning("Moon Residence: the girl has no Animation component (import her as Legacy).");
            else
            {
                av.anim.playAutomatically = false;
                av.anim.cullingType = AnimationCullingType.AlwaysAnimate;
            }
            av.helmet = Find.Child(model.transform, "Helmet")?.gameObject;
            av.backpack = Find.Child(model.transform, "Backpack")?.gameObject;
            av.keys = Find.Child(model.transform, "HandKeys")?.gameObject;
            foreach (var r in model.GetComponentsInChildren<SkinnedMeshRenderer>()) r.updateWhenOffscreen = true;
            av.Suit(false, false);
            av.transform.SetPositionAndRotation(pos, Quaternion.Euler(0f, yawDeg, 0f));
            av.Play("Idle");
            return av;
        }

        public void Suit(bool helmetOn, bool keysInHand)
        {
            if (helmet) helmet.SetActive(helmetOn);
            if (backpack) backpack.SetActive(helmetOn);
            if (keys) keys.SetActive(keysInHand);
        }

        public void Play(string clip, float fade = 0.25f)
        {
            if (anim == null || anim[clip] == null) return;
            if (current == clip && anim.IsPlaying(clip)) return;
            current = clip;
            anim.CrossFade(clip, fade);
        }

        public float Length(string clip) => anim != null && anim[clip] != null ? anim[clip].length : 1f;

        /// <summary>Play a one-shot clip and wait for it to finish, then fall back to Idle.</summary>
        public IEnumerator Do(string clip, float speed = 1f)
        {
            if (anim == null || anim[clip] == null) { yield return new WaitForSeconds(0.6f); yield break; }
            anim[clip].speed = speed;
            anim[clip].wrapMode = WrapMode.Once;
            current = clip;
            anim.CrossFade(clip, 0.2f);
            yield return new WaitForSeconds(anim[clip].length / speed - 0.15f);
            Play("Idle", 0.3f);
        }

        public void FaceToward(Vector3 point) => StartCoroutine(Turn(point));

        IEnumerator Turn(Vector3 point)
        {
            var d = Damp.Flat(point - transform.position);
            if (d.sqrMagnitude < 1e-4f) yield break;
            var target = Quaternion.LookRotation(d.normalized, Vector3.up);
            while (Quaternion.Angle(transform.rotation, target) > 1f)
            {
                transform.rotation = Quaternion.RotateTowards(transform.rotation, target, 360f * Time.deltaTime);
                yield return null;
            }
        }

        public bool Walking => walking != null;

        public void Stop()
        {
            if (walking != null) StopCoroutine(walking);
            walking = null;
            Play("Idle");
        }

        /// <summary>Walk through the points (flat; height comes from Ground) and call onArrive at the end.</summary>
        public void WalkPath(IList<Vector3> points, Action onArrive = null, Vector3? faceAtEnd = null)
        {
            Stop();
            walking = StartCoroutine(WalkRoutine(points, onArrive, faceAtEnd));
        }

        IEnumerator WalkRoutine(IList<Vector3> points, Action onArrive, Vector3? faceAtEnd)
        {
            Play("Walk", 0.2f);
            for (int i = 0; i < points.Count; i++)
            {
                var target = points[i];
                while (true)
                {
                    var p = transform.position;
                    var d = Damp.Flat(target - p);
                    float dist = d.magnitude;
                    float step = walkSpeed * Time.deltaTime;
                    if (dist <= step + 0.01f) break;
                    var dir = d / dist;
                    var want = Quaternion.LookRotation(dir, Vector3.up);
                    transform.rotation = Quaternion.Slerp(transform.rotation, want, Damp.K(9f, Time.deltaTime));
                    // only move at full speed when roughly facing the way she is going
                    float facing = Mathf.Clamp01(Vector3.Dot(transform.forward, dir) * 1.4f);
                    p += dir * step * Mathf.Max(0.25f, facing);
                    p.y = Ground(p);
                    transform.position = p;
                    yield return null;
                }
                var end = target;
                end.y = Ground(end);
                transform.position = end;
            }
            walking = null;
            Play("Idle", 0.3f);
            if (faceAtEnd.HasValue) yield return Turn(faceAtEnd.Value);
            onArrive?.Invoke();
        }
    }
}
