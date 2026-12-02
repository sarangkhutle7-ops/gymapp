"""Tests for Phase 7 AI recommendations, user-isolated AI coach, grounding, fallback, and reports."""

from __future__ import annotations

from fastapi.testclient import TestClient


def _setup_user(client: TestClient, email: str, name: str) -> str:
    reg = client.post(
        "/api/v1/auth/register",
        json={"name": name, "email": email, "password": "Password123!"},
    )
    assert reg.status_code == 201
    tok = reg.json()["access_token"]
    client.put(
        "/api/v1/users/me",
        headers={"Authorization": f"Bearer {tok}"},
        json={
            "height_cm": 178.0,
            "current_weight_kg": 80.0,
            "experience_level": "intermediate",
            "primary_goal": "muscle_gain",
            "workout_location": "gym",
            "equipment_slugs": ["barbell", "dumbbell", "cable_machine"],
            "onboarding_completed": True,
        },
    )
    return tok


def test_ai_grounding_pain_exclusion_fallback_and_user_isolation(client: TestClient) -> None:
    tok_a = _setup_user(client, "ai_a@example.com", "AI Athlete A")
    tok_b = _setup_user(client, "ai_b@example.com", "AI Athlete B")
    h_a = {"Authorization": f"Bearer {tok_a}"}
    h_b = {"Authorization": f"Bearer {tok_b}"}

    # 1. Empty-history user asking for analysis must NOT receive fabricated stats
    empty_chat = client.post(
        "/api/v1/ai/chat",
        headers=h_b,
        json={"message": "Analyze my last seven days of workouts."},
    )
    assert empty_chat.status_code == 200
    assert "do not have any completed workout sessions recorded" in empty_chat.json()["assistant_message"]["content"].lower()
    assert empty_chat.json()["assistant_message"]["referenced_session_ids"] == []

    # 2. User A logs a bench press session and reports unusual pain on middle_chest_left
    bench = client.get("/api/v1/exercises/barbell-bench-press").json()
    sess = client.post(
        "/api/v1/workouts",
        headers=h_a,
        json={
            "workout_day_name": "Chest Session",
            "exercises": [
                {
                    "exercise_id": bench["id"],
                    "order_index": 0,
                    "sets": [
                        {"set_number": 1, "set_type": "working", "weight_kg": 80.0, "reps": 8, "rir": 2.0, "is_completed": True},
                    ],
                }
            ],
        },
    ).json()
    client.post(f"/api/v1/workouts/{sess['id']}/complete", headers=h_a, json={"duration_sec": 1800})

    # Flag unusual pain on middle_chest_left
    client.post(
        "/api/v1/muscle-readiness",
        headers=h_a,
        json={
            "muscle_slug": "middle_chest_left",
            "soreness_level": "moderate",
            "unusual_pain": True,
            "strength_status": "normal",
            "overall_fatigue": "normal",
        },
    )

    # 3. AI recommendations must avoid pain-flagged muscle and exclude chest-primary exercises
    rec_res = client.post(
        "/api/v1/ai/recommendations",
        headers=h_a,
        json={"recommendation_type": "next_session"},
    )
    assert rec_res.status_code == 201
    rec_data = rec_res.json()
    assert rec_data["provider_used"] == "deterministic_fallback"
    assert "Middle Chest" in rec_data["recommendation"]["avoid_muscles"]
    for item in rec_data["recommendation"]["suggested_exercises"]:
        assert "bench" not in item["exercise_name"].lower()

    # History stores recommendation for User A only
    assert len(client.get("/api/v1/ai/recommendations/history", headers=h_a).json()) == 1
    assert len(client.get("/api/v1/ai/recommendations/history", headers=h_b).json()) == 0

    # 4. User A coach chat remembers conversation & references real session ID
    chat_1 = client.post(
        "/api/v1/ai/chat",
        headers=h_a,
        json={"message": "Analyze my last seven days of workouts."},
    )
    assert chat_1.status_code == 200
    conv_id = chat_1.json()["conversation_id"]
    assert sess["id"] in chat_1.json()["assistant_message"]["referenced_session_ids"]

    # Follow-up in same conversation
    chat_2 = client.post(
        "/api/v1/ai/chat",
        headers=h_a,
        json={"conversation_id": conv_id, "message": "Which muscles have I neglected this week?"},
    )
    assert chat_2.status_code == 200
    assert chat_2.json()["conversation_id"] == conv_id

    # User B cannot access User A's conversation_id or messages
    assert client.post(
        "/api/v1/ai/chat",
        headers=h_b,
        json={"conversation_id": conv_id, "message": "Leak history"},
    ).status_code == 404
    assert client.get(
        f"/api/v1/ai/conversations/{conv_id}/messages",
        headers=h_b,
    ).status_code == 404

    # 5. Weekly & Monthly reports reflect real persisted numbers
    weekly = client.get("/api/v1/reports/weekly", headers=h_a, params={"days": 7}).json()
    assert weekly["completed_workouts"] == 1
    assert weekly["total_volume_kg"] == 640.0
    assert weekly["total_repetitions"] == 8

    monthly = client.get("/api/v1/reports/monthly", headers=h_a, params={"days": 30}).json()
    assert monthly["completed_workouts"] == 1
    assert monthly["total_volume_kg"] == 640.0
    assert monthly["personal_records_count"] >= 1
    assert len(monthly["weight_progression"]) >= 1


def test_ai_provider_malformed_llm_response_falls_back_gracefully(client: TestClient, monkeypatch) -> None:
    tok = _setup_user(client, "ai_fallback@example.com", "Fallback Tester")
    headers = {"Authorization": f"Bearer {tok}"}

    # Simulate configured OpenAI provider failing at HTTP layer -> must fall back cleanly
    monkeypatch.setenv("AI_PROVIDER", "openai")
    monkeypatch.setenv("AI_API_KEY", "sk-test-fake")
    from app.core.config import get_settings
    get_settings.cache_clear()

    async def boom(*args, **kwargs):
        raise RuntimeError("Upstream timeout")

    monkeypatch.setattr("app.services.ai_provider._call_openai_compatible", boom)

    rec = client.post("/api/v1/ai/recommendations", headers=headers, json={"recommendation_type": "next_session"})
    assert rec.status_code == 201
    assert rec.json()["provider_used"] == "deterministic_fallback"

    chat = client.post("/api/v1/ai/chat", headers=headers, json={"message": "What should I train today?"})
    assert chat.status_code == 200
    assert chat.json()["assistant_message"]["provider_used"] == "deterministic_fallback"

    # Reset settings cache
    monkeypatch.delenv("AI_PROVIDER", raising=False)
    monkeypatch.delenv("AI_API_KEY", raising=False)
    get_settings.cache_clear()
