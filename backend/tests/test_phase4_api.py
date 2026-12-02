"""API integration tests for Phase 4 muscle map, explainable recovery, history, and readiness."""

from __future__ import annotations

from fastapi.testclient import TestClient


def _setup_user(client: TestClient, email: str) -> str:
    reg = client.post(
        "/api/v1/auth/register",
        json={"name": "Muscle Tester", "email": email, "password": "Password123!"},
    )
    assert reg.status_code == 201
    token = reg.json()["access_token"]
    client.put(
        "/api/v1/users/me",
        headers={"Authorization": f"Bearer {token}"},
        json={"height_cm": 176.0, "current_weight_kg": 76.0, "onboarding_completed": True},
    )
    return token


def test_workout_populates_stimulus_explainable_recovery_and_readiness(client: TestClient) -> None:
    tok_a = _setup_user(client, "intel_a@example.com")
    tok_b = _setup_user(client, "intel_b@example.com")
    h_a = {"Authorization": f"Bearer {tok_a}"}
    h_b = {"Authorization": f"Bearer {tok_b}"}

    bench = client.get("/api/v1/exercises/barbell-bench-press").json()
    create = client.post(
        "/api/v1/workouts",
        headers=h_a,
        json={
            "workout_day_name": "Push Intelligence Test",
            "exercises": [
                {
                    "exercise_id": bench["id"],
                    "order_index": 0,
                    "sets": [
                        {"set_number": 1, "set_type": "working", "weight_kg": 75.0, "reps": 8, "rir": 1.0, "is_completed": True},
                        {"set_number": 2, "set_type": "working", "weight_kg": 75.0, "reps": 8, "rir": 1.0, "is_completed": True},
                        {"set_number": 3, "set_type": "working", "weight_kg": 75.0, "reps": 8, "rir": 1.0, "is_completed": True},
                    ],
                }
            ],
        },
    ).json()

    comp = client.post(
        f"/api/v1/workouts/{create['id']}/complete",
        headers=h_a,
        json={"duration_sec": 1800, "sleep_hours_prior": 5.5},
    )
    assert comp.status_code == 200

    # Muscle map shows middle_chest_left as recently_trained, quads as not_recently_trained
    mmap = client.get("/api/v1/muscle-map", headers=h_a, params={"period": "today"}).json()
    assert mmap["model_version_tag"] == "v1.0.0"
    by_slug = {m["muscle_slug"]: m for m in mmap["muscles"]}
    assert by_slug["middle_chest_left"]["visual_state"] == "recently_trained"
    assert by_slug["middle_chest_left"]["stimulus_score"] > 0
    assert by_slug["quadriceps_left"]["visual_state"] == "not_recently_trained"

    # Recovery endpoint exposes model_version_tag, calculation_inputs, formula_breakdown
    rec = client.get("/api/v1/muscle-recovery", headers=h_a).json()
    chest_rec = next(e for e in rec["estimates"] if e["muscle_slug"] == "middle_chest_left")
    assert chest_rec["model_version_tag"] == "v1.0.0"
    assert chest_rec["calculation_inputs"]["sleep_hours_prior"] == 5.5
    assert chest_rec["formula_breakdown"]["sleep_factor"] == 1.15
    assert chest_rec["remaining_hours"] > 0

    # Muscle history returns daily rollup
    hist = client.get("/api/v1/muscle-history", headers=h_a, params={"muscle_slug": "middle_chest_left"}).json()
    assert len(hist["entries"]) == 1
    assert hist["entries"][0]["total_stimulus"] > 0

    # Readiness check with unusual_pain=True triggers avoid_demanding_training override
    ready_res = client.post(
        "/api/v1/muscle-readiness",
        headers=h_a,
        json={
            "muscle_slug": "middle_chest_left",
            "soreness_level": "mild",
            "unusual_pain": True,
            "strength_status": "normal",
            "overall_fatigue": "normal",
        },
    )
    assert ready_res.status_code == 201
    assert ready_res.json()["computed_status"] == "avoid_demanding_training"
    assert ready_res.json()["pain_or_weakness_override"] is True

    # Updated readiness status surfaces on /muscle-map
    mmap_after = client.get("/api/v1/muscle-map", headers=h_a).json()
    chest_after = next(m for m in mmap_after["muscles"] if m["muscle_slug"] == "middle_chest_left")
    assert chest_after["latest_readiness_status"] == "avoid_demanding_training"

    # User B has zero recovery estimates or history
    assert client.get("/api/v1/muscle-recovery", headers=h_b).json()["estimates"] == []
    assert client.get("/api/v1/muscle-history", headers=h_b).json()["entries"] == []
