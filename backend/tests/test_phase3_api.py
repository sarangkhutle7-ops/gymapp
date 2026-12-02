"""API integration tests for Phase 3 workout logging, idempotency, 409 conflicts, PRs, and isolation."""

from __future__ import annotations

import uuid

from fastapi.testclient import TestClient


def _register_and_profile(client: TestClient, email: str, name: str) -> str:
    reg = client.post(
        "/api/v1/auth/register",
        json={"name": name, "email": email, "password": "Password123!"},
    )
    assert reg.status_code == 201
    token = reg.json()["access_token"]
    client.put(
        "/api/v1/users/me",
        headers={"Authorization": f"Bearer {token}"},
        json={"height_cm": 178.0, "current_weight_kg": 80.0, "onboarding_completed": True},
    )
    return token


def _headers(token: str, idem: str | None = None) -> dict[str, str]:
    out = {"Authorization": f"Bearer {token}"}
    if idem:
        out["Idempotency-Key"] = idem
    return out


def test_workout_lifecycle_idempotency_conflict_and_prs(client: TestClient) -> None:
    tok_a = _register_and_profile(client, "track_a@example.com", "Tracker A")
    tok_b = _register_and_profile(client, "track_b@example.com", "Tracker B")

    bench = client.get("/api/v1/exercises/barbell-bench-press").json()
    pullup = client.get("/api/v1/exercises/pull-up").json()

    client_uuid = str(uuid.uuid4())
    idem_create = f"create-{client_uuid}"
    payload = {
        "client_session_id": client_uuid,
        "workout_day_name": "Upper Power",
        "exercises": [
            {
                "exercise_id": bench["id"],
                "order_index": 0,
                "sets": [
                    {"set_number": 1, "set_type": "warmup", "weight_kg": 40.0, "reps": 10, "is_completed": True},
                    {"set_number": 2, "set_type": "working", "weight_kg": 80.0, "reps": 8, "rir": 2.0, "rest_sec": 120, "is_completed": True},
                    {"set_number": 3, "set_type": "working", "weight_kg": 80.0, "reps": 8, "rir": 1.5, "rest_sec": 120, "is_completed": True},
                ],
            },
            {
                "exercise_id": pullup["id"],
                "order_index": 1,
                "sets": [
                    {"set_number": 1, "set_type": "working", "weight_kg": 0.0, "reps": 10, "rir": 2.0, "is_completed": True},
                ],
            },
        ],
    }

    create_1 = client.post("/api/v1/workouts", headers=_headers(tok_a, idem_create), json=payload)
    assert create_1.status_code == 201
    s1 = create_1.json()
    assert s1["idempotent_replay"] is False
    assert s1["revision"] == 1

    # Duplicate offline sync with same Idempotency-Key returns 200 without creating a second session
    create_2 = client.post("/api/v1/workouts", headers=_headers(tok_a, idem_create), json=payload)
    assert create_2.status_code == 200
    assert create_2.json()["id"] == s1["id"]
    assert create_2.json()["idempotent_replay"] is True

    # Duplicate sync via client_session_id even with different Idempotency-Key also replays cleanly
    create_3 = client.post("/api/v1/workouts", headers=_headers(tok_a, "other-key"), json=payload)
    assert create_3.status_code == 200
    assert create_3.json()["id"] == s1["id"]

    # Complete session idempotently
    comp_1 = client.post(
        f"/api/v1/workouts/{s1['id']}/complete",
        headers=_headers(tok_a, "complete-1"),
        json={"duration_sec": 2700, "sleep_hours_prior": 7.5},
    )
    assert comp_1.status_code == 200
    completed = comp_1.json()
    assert completed["status"] == "completed"
    assert completed["revision"] == 2
    # Bench working vol: (80*8)*2 = 1280 (warmup excluded); Pullup system vol: (80*0.95)*10 = 760 -> total 2040.0
    assert completed["total_volume_kg"] == 2040.0
    assert completed["total_external_volume_kg"] == 1280.0
    assert len(completed["new_personal_records"]) >= 4
    assert "middle_chest" in completed["muscle_contributions"]

    # Replaying complete does NOT double PRs or bump revision
    comp_2 = client.post(
        f"/api/v1/workouts/{s1['id']}/complete",
        headers=_headers(tok_a, "complete-1"),
        json={"duration_sec": 2700},
    )
    assert comp_2.status_code == 200
    assert comp_2.json()["idempotent_replay"] is True
    assert comp_2.json()["revision"] == 2

    # Stale expected_revision triggers 409 Conflict with server state
    stale_put = client.put(
        f"/api/v1/workouts/{s1['id']}",
        headers=_headers(tok_a),
        json={"expected_revision": 1, "session_notes": "Stale offline edit"},
    )
    assert stale_put.status_code == 409
    assert stale_put.json()["detail"]["server_revision"] == 2

    # Valid expected_revision succeeds and updates PRs cleanly
    valid_put = client.put(
        f"/api/v1/workouts/{s1['id']}",
        headers=_headers(tok_a),
        json={
            "expected_revision": 2,
            "session_notes": "Felt strong",
            "exercises": [
                {
                    "exercise_id": bench["id"],
                    "order_index": 0,
                    "sets": [
                        {"set_number": 1, "set_type": "working", "weight_kg": 90.0, "reps": 5, "rir": 1.0, "is_completed": True}
                    ],
                }
            ],
        },
    )
    assert valid_put.status_code == 200
    assert valid_put.json()["revision"] == 3
    assert valid_put.json()["total_volume_kg"] == 450.0

    # Personal records updated cleanly to 90.0 max_weight
    prs = client.get("/api/v1/personal-records", headers=_headers(tok_a)).json()
    bench_max = next(p for p in prs if p["exercise_id"] == bench["id"] and p["record_type"] == "max_weight")
    assert bench_max["value"] == 90.0

    # Dashboard reflects completed workout & weekly volume
    dash = client.get("/api/v1/dashboard/summary", headers=_headers(tok_a)).json()
    assert dash["weekly_workouts_completed"] == 1
    assert dash["weekly_volume_kg"] == 450.0
    assert dash["training_streak_days"] >= 1
    assert len(dash["recently_trained_muscles"]) >= 1

    # User B cannot access User A's workout or PRs
    assert client.get(f"/api/v1/workouts/{s1['id']}", headers=_headers(tok_b)).status_code == 404
    assert client.get("/api/v1/workouts/history", headers=_headers(tok_b)).json()["total"] == 0
    assert client.get("/api/v1/personal-records", headers=_headers(tok_b)).json() == []
