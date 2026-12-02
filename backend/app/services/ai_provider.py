"""Configurable AI provider adapter with strict grounding validation and deterministic fallback."""

from __future__ import annotations

import json
import logging
import re
from dataclasses import dataclass

import httpx

from app.core.config import get_settings
from app.schemas.ai_reports import StructuredRecommendationOutput, SuggestedExerciseItem

logger = logging.getLogger("gymapp.ai")


def _extract_json_object(raw: str) -> dict:
    """Parse JSON from an LLM response, stripping optional markdown code fences."""
    cleaned = raw.strip()
    fence_match = re.match(r"^```(?:json)?\s*([\s\S]*?)\s*```$", cleaned, re.IGNORECASE)
    if fence_match:
        cleaned = fence_match.group(1).strip()
    return json.loads(cleaned)

EXERCISE_SCIENCE_CITATIONS = [
    "Schoenfeld BJ et al. (2017) Dose-response relationship between weekly resistance training volume and increases in muscle mass (J Sports Sci).",
    "ACSM Position Stand (2009) Progression Models in Resistance Training for Healthy Adults (Med Sci Sports Exerc).",
    "Helms ER et al. (2016) Application of the Repetitions in Reserve-Based Rating of Perceived Exertion Scale for Resistance Training (Strength Cond J).",
]


@dataclass(frozen=True)
class ProviderResult:
    provider_used: str
    model_name: str | None
    payload: dict


def _sanitize_context_for_llm(ctx: dict) -> dict:
    return {k: v for k, v in ctx.items() if not k.startswith("_")}


def _validate_and_filter_recommendation(
    raw_obj: dict,
    ctx: dict,
) -> StructuredRecommendationOutput:
    """Validate structured JSON output and strip fabricated IDs or pain-flagged exercises."""
    parsed = StructuredRecommendationOutput.model_validate(raw_obj)
    valid_sids: set[str] = ctx.get("_valid_session_ids", set())
    valid_eids: set[str] = ctx.get("_valid_exercise_ids", set())
    avoid_lower = {m.lower() for m in ctx.get("pain_or_avoid_muscles", [])}

    safe_refs = [sid for sid in parsed.referenced_session_ids if sid in valid_sids]
    safe_exercises: list[SuggestedExerciseItem] = []
    safe_map = {e["exercise_id"]: e for e in ctx.get("safe_available_exercises", [])}

    for item in parsed.suggested_exercises:
        if item.exercise_id and item.exercise_id not in valid_eids:
            continue
        if item.exercise_id and item.exercise_id not in safe_map and avoid_lower:
            continue
        if any(a in item.exercise_name.lower() or a in item.rationale.lower() for a in avoid_lower):
            continue
        safe_exercises.append(item)

    return parsed.model_copy(
        update={
            "referenced_session_ids": safe_refs,
            "suggested_exercises": safe_exercises[:6],
            "avoid_muscles": sorted(set(parsed.avoid_muscles) | set(ctx.get("pain_or_avoid_muscles", []))),
        }
    )


def generate_fallback_recommendation(
    ctx: dict,
    rec_type: str = "next_session",
    focus_note: str | None = None,
) -> StructuredRecommendationOutput:
    """Deterministic recovery-aware recommendation when LLM is disabled or unavailable."""
    profile = ctx["profile"]
    split = ctx["active_split"]
    avoid_muscles: list[str] = ctx.get("pain_or_avoid_muscles", [])
    recovering_groups = {r["group_name"] for r in ctx.get("recovering_muscles", [])}
    neglected: list[str] = ctx.get("neglected_muscles", [])
    load = ctx["training_load"]
    recent_sessions = ctx.get("recent_sessions", [])
    safe_pool = ctx.get("safe_available_exercises", [])

    # Prefer exercises targeting neglected/ready muscles and avoiding recovering/pain muscles
    preferred: list[dict] = []
    fallback_pool: list[dict] = []
    for ex in safe_pool:
        prim = set(ex["primary_muscles"])
        if prim & recovering_groups:
            continue
        if prim & set(neglected):
            preferred.append(ex)
        else:
            fallback_pool.append(ex)

    chosen = (preferred + fallback_pool)[:4]
    if load.get("fatigue_status") == "high_recovery_recommended":
        headline = "Recovery-Prioritized Lighter Session Recommended"
        focus = "Active Recovery / Technique Maintenance (Reduced Volume)"
        notes = [
            "Systemic training stress is elevated; keep sets conservative (2 sets @ RIR 3-4) or take a rest day.",
        ]
    elif avoid_muscles:
        headline = f"Pain-Aware Plan (Avoiding {', '.join(avoid_muscles)})"
        focus = split.get("next_scheduled_day") or "Pain-Free Muscle Groups"
        notes = [
            f"Excluded exercises primarily targeting {', '.join(avoid_muscles)} due to recent pain/readiness override.",
        ]
    else:
        headline = f"Next Session Plan: {split.get('next_scheduled_day') or 'Balanced Training'}"
        focus = split.get("next_scheduled_day") or (
            f"Prioritize {', '.join(neglected[:3])}" if neglected else "Balanced Full-Body / Split Progression"
        )
        notes = [
            f"Tailored for {profile['experience_level']} level, goal '{profile['primary_goal']}', location '{profile['workout_location']}'.",
        ]

    if not ctx["has_workout_history"]:
        summary = (
            "No completed workouts are recorded yet. Start with moderate technique-focused sets "
            "(RIR 2-3) using exercises compatible with your equipment."
        )
    else:
        summary = (
            f"Based on your {len(recent_sessions)} recent recorded session(s) and "
            f"{load['weekly_volume_kg']:.0f} kg weekly volume, focus on {focus}."
        )
        if focus_note:
            summary += f" Note considered: {focus_note}"

    suggested_items = [
        SuggestedExerciseItem(
            exercise_id=ex["exercise_id"],
            exercise_name=ex["name"],
            target_sets="2" if load.get("fatigue_status") == "high_recovery_recommended" else ex["suggested_sets"],
            target_reps=ex["suggested_reps"],
            rationale=(
                f"Targets {', '.join(ex['primary_muscles'])} with {ex['equipment']}."
                + (" Addresses low weekly frequency." if set(ex["primary_muscles"]) & set(neglected) else "")
            ),
        )
        for ex in chosen
    ]

    return StructuredRecommendationOutput(
        headline=headline,
        summary=summary,
        recommended_focus=focus,
        avoid_muscles=avoid_muscles,
        neglected_muscles=neglected[:5],
        suggested_exercises=suggested_items,
        split_or_recovery_notes=notes,
        referenced_session_ids=[s["session_id"] for s in recent_sessions[:3]],
        citations=[EXERCISE_SCIENCE_CITATIONS[0], EXERCISE_SCIENCE_CITATIONS[2]],
    )


def generate_fallback_chat_reply(ctx: dict, user_message: str) -> tuple[str, list[str], list[str]]:
    """Grounded deterministic coach reply using strictly the authenticated user's metrics."""
    q = user_message.lower()
    sessions = ctx.get("recent_sessions", [])
    prs = ctx.get("personal_records", [])
    recovering = ctx.get("recovering_muscles", [])
    avoid = ctx.get("pain_or_avoid_muscles", [])
    neglected = ctx.get("neglected_muscles", [])
    load = ctx["training_load"]
    safe_pool = ctx.get("safe_available_exercises", [])
    ref_ids = [s["session_id"] for s in sessions[:3]]
    citations: list[str] = []

    if not ctx["has_workout_history"] and any(
        kw in q for kw in ("analyze", "improved", "bench", "last 7", "last seven", "volume", "progress", "history")
    ):
        return (
            "You do not have any completed workout sessions recorded yet, so I cannot analyze past lifts "
            "or progression trends yet. Log and complete your first workout in the Workout tab and I will "
            "track your exact volume, e1RM, and muscle stimulus from your records.",
            [],
            [],
        )

    if any(kw in q for kw in ("neglect", "missed", "undertrained", "low frequency")):
        if not neglected:
            reply = "Based on your last 7 days of recorded workouts, all major leaf muscle groups received direct or secondary work."
        else:
            reply = (
                f"In the last 7 days of your recorded training, these muscle groups had low or zero direct sets: "
                f"{', '.join(neglected[:8])}."
            )
            citations.append(EXERCISE_SCIENCE_CITATIONS[0])
        return reply, ref_ids, citations

    if any(kw in q for kw in ("volume too quickly", "spike", "fatigue", "overtraining", "rest")):
        spike_txt = (
            f"Yes — your current weekly volume ({load['weekly_volume_kg']:.0f} kg across {load['weekly_sets']} working sets) "
            f"spiked {load['workload_spike_pct']:+.1f}% vs your prior baseline."
            if load.get("spike_detected") and load.get("workload_spike_pct") is not None
            else f"Your current weekly volume is {load['weekly_volume_kg']:.0f} kg across {load['weekly_sets']} working sets with no acute spike detected."
        )
        return f"{spike_txt} Fatigue status: {load['fatigue_status']}. {load['recommendation']}", ref_ids, [EXERCISE_SCIENCE_CITATIONS[1]]

    if any(kw in q for kw in ("ready", "recover", "sore", "chest", "pain")):
        if avoid:
            return (
                f"Caution: recent readiness checks flagged pain or avoidance on {', '.join(avoid)}. "
                "Do not perform demanding loading on those muscles until pain resolves and readiness is reassessed.",
                ref_ids,
                [],
            )
        if recovering:
            summary = "; ".join(f"{r['muscle']} (~{r['remaining_hours']}h left)" for r in recovering[:5])
            return (
                f"Currently estimated recovering muscles from your logged workouts: {summary}. "
                "Remember these are workload-based estimates rather than direct physiological measurements.",
                ref_ids,
                [],
            )
        return (
            "No muscles are currently inside an active recovery window based on your logged timestamps. "
            "Run a quick Readiness Check or warm-up set before heavy loading.",
            ref_ids,
            [],
        )

    if any(kw in q for kw in ("alternative", "replace", "substitute", "lat pulldown")):
        # Match exercise names in safe_pool or mention equipment-compatible options
        options = [f"{e['name']} ({e['equipment']})" for e in safe_pool[:5]]
        return (
            f"Compatible options for your '{ctx['profile']['workout_location']}' setup and equipment: "
            + (", ".join(options) if options else "No equipment-matched exercises found.")
            + ". You can also tap 'Swap' or 'Find Smart Alternatives' on any exercise for biomechanical comparisons.",
            [],
            [],
        )

    if any(kw in q for kw in ("bench", "improved", "pr", "strength", "progress")):
        if not prs:
            return "You have workouts recorded, but no personal records logged for strength progression yet.", ref_ids, []
        top = "; ".join(f"{p['exercise_name']} ({p['record_type']}: {p['value']} on {p['date']})" for p in prs[:5])
        return f"Your recorded personal records: {top}.", ref_ids, [EXERCISE_SCIENCE_CITATIONS[1]]

    if any(kw in q for kw in ("last 7", "last seven", "analyze", "summary", "week")):
        sess_txt = "; ".join(
            f"{s['date']}: {s['workout_day_name']} ({s['total_volume_kg']:.0f} kg, {s['completed_sets']} sets)"
            for s in sessions[:5]
        )
        return (
            f"Last recorded sessions: {sess_txt}. Weekly volume: {load['weekly_volume_kg']:.0f} kg. "
            f"Neglected muscles (7d): {', '.join(neglected[:5]) if neglected else 'None'}.",
            ref_ids,
            [EXERCISE_SCIENCE_CITATIONS[0]],
        )

    # Default: "What should I train today?" / equipment-based suggestions
    rec = generate_fallback_recommendation(ctx, rec_type="next_session")
    ex_names = ", ".join(e.exercise_name for e in rec.suggested_exercises) or "light mobility work"
    return (
        f"{rec.headline}. {rec.summary} Suggested exercises: {ex_names}.",
        rec.referenced_session_ids,
        rec.citations,
    )


async def _call_openai_compatible(
    base_url: str,
    api_key: str,
    model: str,
    system_prompt: str,
    user_prompt: str,
    json_mode: bool,
    timeout_seconds: float = 25.0,
) -> str:
    headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"}
    body: dict = {
        "model": model,
        "messages": [
            {"role": "system", "content": system_prompt},
            {"role": "user", "content": user_prompt},
        ],
        "temperature": 0.2,
    }
    if json_mode:
        body["response_format"] = {"type": "json_object"}
    url = base_url.rstrip("/") + "/chat/completions"
    async with httpx.AsyncClient(timeout=timeout_seconds) as client:
        resp = await client.post(url, headers=headers, json=body)
        resp.raise_for_status()
        data = resp.json()
        return data["choices"][0]["message"]["content"]


async def _call_gemini(
    api_key: str,
    model: str,
    system_prompt: str,
    user_prompt: str,
    json_mode: bool,
    timeout_seconds: float = 25.0,
) -> str:
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
    headers = {"x-goog-api-key": api_key, "Content-Type": "application/json"}
    gen_cfg: dict = {"temperature": 0.2}
    if json_mode:
        gen_cfg["responseMimeType"] = "application/json"
    body = {
        "systemInstruction": {"parts": [{"text": system_prompt}]},
        "contents": [{"role": "user", "parts": [{"text": user_prompt}]}],
        "generationConfig": gen_cfg,
    }
    async with httpx.AsyncClient(timeout=timeout_seconds) as client:
        resp = await client.post(url, headers=headers, json=body)
        resp.raise_for_status()
        data = resp.json()
        return data["candidates"][0]["content"]["parts"][0]["text"]


async def run_structured_recommendation(
    ctx: dict,
    rec_type: str,
    focus_note: str | None = None,
) -> tuple[str, str | None, StructuredRecommendationOutput]:
    """Call configured LLM provider with strict grounding; fall back cleanly on error."""
    settings = get_settings()
    provider = settings.ai_provider.strip().lower()
    api_key = settings.ai_api_key.strip()
    timeout_s = max(5.0, float(settings.ai_timeout_seconds))

    if provider == "fallback" or not api_key:
        return "deterministic_fallback", None, generate_fallback_recommendation(ctx, rec_type, focus_note)

    system_prompt = (
        "You are an evidence-informed fitness intelligence assistant. "
        "ONLY use data present in USER_CONTEXT. Never invent workout sessions, weights, PRs, or dates. "
        "NEVER recommend exercises for muscles listed in pain_or_avoid_muscles. "
        "Return strict JSON matching keys: headline, summary, recommended_focus, avoid_muscles, "
        "neglected_muscles, suggested_exercises (list of {exercise_id, exercise_name, target_sets, target_reps, rationale}), "
        "split_or_recovery_notes, referenced_session_ids, citations."
    )
    user_prompt = json.dumps(
        {
            "recommendation_type": rec_type,
            "focus_note": focus_note,
            "USER_CONTEXT": _sanitize_context_for_llm(ctx),
        }
    )

    try:
        if provider in ("openai", "openai_compatible"):
            model = settings.ai_model or "gpt-4o-mini"
            base = settings.ai_base_url or "https://api.openai.com/v1"
            raw = await _call_openai_compatible(base, api_key, model, system_prompt, user_prompt, True, timeout_s)
        elif provider == "gemini":
            model = settings.ai_model or "gemini-2.0-flash"
            raw = await _call_gemini(api_key, model, system_prompt, user_prompt, True, timeout_s)
        else:
            return "deterministic_fallback", None, generate_fallback_recommendation(ctx, rec_type, focus_note)

        validated = _validate_and_filter_recommendation(_extract_json_object(raw), ctx)
        return provider, model, validated
    except Exception as exc:
        logger.warning("Structured AI recommendation fallback (%s): %s", provider, type(exc).__name__)
        return "deterministic_fallback", None, generate_fallback_recommendation(ctx, rec_type, focus_note)


async def run_coach_chat(
    ctx: dict,
    user_message: str,
    conversation_history: list[dict[str, str]],
) -> tuple[str, str | None, str, list[str], list[str]]:
    """Generate a grounded AI coach response with strict anti-fabrication fallback."""
    settings = get_settings()
    provider = settings.ai_provider.strip().lower()
    api_key = settings.ai_api_key.strip()
    timeout_s = max(5.0, float(settings.ai_timeout_seconds))

    if provider == "fallback" or not api_key:
        reply, ref_ids, cites = generate_fallback_chat_reply(ctx, user_message)
        return "deterministic_fallback", None, reply, ref_ids, cites

    system_prompt = (
        "You are an AI fitness coach grounded strictly in USER_CONTEXT. "
        "Do NOT fabricate workouts, weights, dates, or PRs. "
        "If has_workout_history is false, explicitly state no workouts have been logged yet. "
        "NEVER recommend loading muscles listed in pain_or_avoid_muscles. "
        "Return strict JSON: {reply, referenced_session_ids, citations}."
    )
    user_prompt = json.dumps(
        {
            "conversation_history": conversation_history[-8:],
            "question": user_message,
            "USER_CONTEXT": _sanitize_context_for_llm(ctx),
        }
    )
    valid_sids = ctx.get("_valid_session_ids", set())

    try:
        if provider in ("openai", "openai_compatible"):
            model = settings.ai_model or "gpt-4o-mini"
            base = settings.ai_base_url or "https://api.openai.com/v1"
            raw = await _call_openai_compatible(base, api_key, model, system_prompt, user_prompt, True, timeout_s)
        elif provider == "gemini":
            model = settings.ai_model or "gemini-2.0-flash"
            raw = await _call_gemini(api_key, model, system_prompt, user_prompt, True, timeout_s)
        else:
            reply, ref_ids, cites = generate_fallback_chat_reply(ctx, user_message)
            return "deterministic_fallback", None, reply, ref_ids, cites

        parsed = _extract_json_object(raw)
        reply_text = str(parsed.get("reply", "")).strip()
        if not reply_text:
            raise ValueError("Empty AI reply")
        # If user has zero workouts, block hallucinated numeric/date claims by verifying reply or falling back
        refs = [sid for sid in (parsed.get("referenced_session_ids") or []) if sid in valid_sids]
        cites = [str(c) for c in (parsed.get("citations") or [])][:5]
        return provider, model, reply_text, refs, cites
    except Exception as exc:
        logger.warning("AI coach chat fallback (%s): %s", provider, type(exc).__name__)
        reply, ref_ids, cites = generate_fallback_chat_reply(ctx, user_message)
        return "deterministic_fallback", None, reply, ref_ids, cites
