"""API integration tests for Phase 6 overload, balance, exercise alternatives, and training load."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient


def _create_user(client: TestClient, email: str) -> str:
    reg = client.post(
        "/api/v1/auth/register",
        json={"name": "Phase6 Athlete", "email": email, "password": "Password123!"},
    )
    assert reg.status_code == 201
    tok = reg.json()["access_token"]
    client.put(
        "/api/v1/users/me",
        headers={"Authorization": f"Bearer {tok}"},
        json={
            "height_cm": 175.0,
            "current_weight_kg": 75.0,
            "experience_level": "intermediate",
            "primary_goal": "muscle_gain",
            "workout_location": "home",
            "equipment_slugs": ["dumbbell", "bodyweight"],
            "onboarding_completed": True,
        },
    )
    return tok


def test_phase6_progression_balance_alternatives_and_load_spike(client: TestClient) -> None:
    tok_a = _create_user(client, "p6_a@example.com")
    tok_b = _create_user(client, "p6_b@example.com")
    h_a = {"Authorization": f"Bearer {tok_a}"}
    h_b = {"Authorization": f"Bearer {tok_b}"}

    bench = client.get("/api/v1/exercises/barbell-bench-press").json()
    db_curl = client.get("/api/v1/exercises/dumbbell-bicep-curl").json()

    now = datetime.now(timezone.utc)
    # Two baseline weeks at light volume, then current week with overload + unilateral L/R imbalance + volume spike
    sessions = [
        (now - timedelta(days=15), 50.0, 8, "left", 3),
        (now - timedelta(days=8), 50.0, 9, "right", 3),
        (now - timedelta(hours=2), 50.0, 10, "right", 6),
    ]

    for idx, (dt, weight, reps, arm_side, sets_cnt) in enumerate(sessions):
        sets_payload = [
            {"set_number": i + 1, "set_type": "working", "side": arm_side, "weight_kg": 15.0, "reps": 10, "rir": 2.0, "is_completed": True}
            for i in range(sets_cnt)
        ]
        create = client.post(
            "/api/v1/workouts",
            headers=h_a,
            json={
                "workout_day_name": f"Session {idx + 1}",
                "started_at": dt.isoformat(),
                "exercises": [
                    {
                        "exercise_id": bench["id"],
                        "order_index": 0,
                        "sets": [
                            {"set_number": 1, "set_type": "working", "weight_kg": weight, "reps": reps, "rir": 2.0, "is_completed": True},
                            {"set_number": 2, "set_type": "working", "weight_kg": weight, "reps": reps, "rir": 2.0, "is_completed": True},
                            {"set_number": 3, "set_type": "working", "weight_kg": weight, "reps": reps, "rir": 2.0, "is_completed": True},
                        ] * (2 if idx == 2 else 1),
                    },
                    {
                        "exercise_id": db_curl["id"],
                        "order_index": 1,
                        "side": arm_side,
                        "sets": sets_payload,
                    },
                ],
            },
        ).json()
        comp = client.post(
            f"/api/v1/workouts/{create['id']}/complete",
            headers=h_a,
            json={"completed_at": (dt + timedelta(minutes=45)).isoformat(), "duration_sec": 2700, "sleep_hours_prior": 5.5 if idx == 2 else 7.5},
        )
        assert comp.status_code == 200

    # 1. Progression endpoint shows improved trend and conservative load suggestion
    prog = client.get(f"/api/v1/progression/{bench['id']}", headers=h_a).json()
    assert prog["latest_trend"] == "improved"
    assert prog["recommendation_code"] == "increase_load"
    assert len(prog["history"]) == 3
    assert "max_weight" in prog["personal_records"]

    # 2. Muscle balance shows unilateral right-arm excess in last 7 days + disclaimer
    bal = client.get("/api/v1/muscle-balance", headers=h_a, params={"days": 7}).json()
    assert "does not measure or prove physical muscle-size asymmetry" in bal["disclaimer"]
    arms_uni = next(u for u in bal["unilateral_deltas"] if "Arms" in u["region_name"])
    assert arms_uni["right_sets"] > arms_uni["left_sets"]
    assert arms_uni["status"] == "review_distribution"

    # 3. Exercise replacement filters cable-crossover for home/dumbbell user -> Dumbbell Chest Fly
    alts = client.get("/api/v1/exercises/cable-crossover/alternatives", headers=h_a).json()
    alt_slugs = [a["slug"] for a in alts["alternatives"]]
    assert "dumbbell-chest-fly" in alt_slugs
    assert "pec-deck-fly" not in alt_slugs  # excluded because user is home/dumbbell only

    # 4. Training load detects acute spike vs prior 2 baseline weeks
    load = client.get("/api/v1/training-load", headers=h_a).json()
    assert len(load["history"]) >= 3
    assert load["spike_detected"] is True
    assert load["fatigue_status"] in ("elevated", "high_recovery_recommended")

    fat_hist = client.get("/api/v1/fatigue-history", headers=h_a).json()
    assert len(fat_hist) >= 1

    # 5. User B isolation
    assert client.get(f"/api/v1/progression/{bench['id']}", headers=h_b).json()["history"] == []
    assert client.get("/api/v1/fatigue-history", headers=h_b).json() == []
