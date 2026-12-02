"""Phase 8 full-stack E2E smoke test spanning Phases 1 through 7 with strict user isolation."""

from __future__ import annotations

import uuid

from fastapi.testclient import TestClient


def test_full_end_to_end_user_journey(client: TestClient) -> None:
    # 1. Phase 1: Register, onboard profile, BMI calculation, and secondary isolated user
    reg_a = client.post(
        "/api/v1/auth/register",
        json={"name": "E2E Athlete", "email": "e2e_a@example.com", "password": "Password123!"},
    )
    assert reg_a.status_code == 201
    tok_a = reg_a.json()["access_token"]
    h_a = {"Authorization": f"Bearer {tok_a}"}

    reg_b = client.post(
        "/api/v1/auth/register",
        json={"name": "Other Athlete", "email": "e2e_b@example.com", "password": "Password123!"},
    )
    assert reg_b.status_code == 201
    h_b = {"Authorization": f"Bearer {reg_b.json()['access_token']}"}

    upd = client.put(
        "/api/v1/users/me",
        headers=h_a,
        json={
            "height_cm": 175.0,
            "current_weight_kg": 75.0,
            "experience_level": "intermediate",
            "primary_goal": "muscle_gain",
            "workout_location": "gym",
            "weekly_frequency": 4,
            "equipment_slugs": ["barbell", "dumbbell", "cable_machine"],
            "onboarding_completed": True,
        },
    )
    assert upd.status_code == 200
    assert upd.json()["bmi"] == 24.49

    # 2. Phase 2 & 5 alignment: All 24 muscle groups + Z-Anatomy mesh_node_name populated
    muscles = client.get("/api/v1/muscles").json()
    assert len(muscles) == 24
    upper_chest = next(g for g in muscles if g["slug"] == "upper_chest")
    assert all(im["mesh_node_name"] for im in upper_chest["individual_muscles"])

    # 3. Phase 3: Create & complete workout session idempotently
    incline_db = client.get("/api/v1/exercises/incline-dumbbell-press").json()
    idem = str(uuid.uuid4())
    sess = client.post(
        "/api/v1/workouts",
        headers={**h_a, "Idempotency-Key": idem},
        json={
            "workout_day_name": "Upper Push",
            "exercises": [
                {
                    "exercise_id": incline_db["id"],
                    "order_index": 0,
                    "sets": [
                        {"set_number": 1, "set_type": "working", "weight_kg": 30.0, "reps": 10, "rir": 2.0, "is_completed": True},
                        {"set_number": 2, "set_type": "working", "weight_kg": 30.0, "reps": 10, "rir": 1.0, "is_completed": True},
                    ],
                }
            ],
        },
    )
    assert sess.status_code == 201
    sess_id = sess.json()["id"]

    # Duplicate idempotent POST returns original session without double-creating
    dup = client.post(
        "/api/v1/workouts",
        headers={**h_a, "Idempotency-Key": idem},
        json={"workout_day_name": "Upper Push", "exercises": []},
    )
    assert dup.status_code == 200
    assert dup.json()["id"] == sess_id

    done = client.post(f"/api/v1/workouts/{sess_id}/complete", headers=h_a, json={"duration_sec": 2400})
    assert done.status_code == 200
    assert done.json()["status"] == "completed"

    # 4. Phase 4 & 5: Muscle map & readiness assessment
    mmap = client.get("/api/v1/muscle-map", params={"period": "7d"}, headers=h_a).json()
    uc_nodes = [m for m in mmap["muscles"] if m["muscle_group_slug"] == "upper_chest"]
    assert len(uc_nodes) == 2
    assert all(m["stimulus_score"] > 0 for m in uc_nodes)
    assert all(m["mesh_node_name"] for m in uc_nodes)

    ready = client.post(
        "/api/v1/muscle-readiness",
        headers=h_a,
        json={
            "muscle_slug": "upper_chest_left",
            "soreness_level": "moderate",
            "unusual_pain": True,
            "strength_status": "normal",
            "overall_fatigue": "normal",
        },
    )
    assert ready.status_code == 201
    assert ready.json()["pain_or_weakness_override"] is True

    # 5. Phase 6: Overload, balance, substitution, and fatigue load
    prog = client.get(f"/api/v1/progression/{incline_db['id']}", headers=h_a)
    assert prog.status_code == 200
    bal = client.get("/api/v1/muscle-balance", headers=h_a)
    assert bal.status_code == 200
    alts = client.get(f"/api/v1/exercises/{incline_db['id']}/alternatives", headers=h_a)
    assert alts.status_code == 200
    load = client.get("/api/v1/training-load", headers=h_a)
    assert load.status_code == 200

    # 6. Phase 7: AI recommendation, AI coach chat, weekly/monthly reports, and cross-user isolation
    rec = client.post("/api/v1/ai/recommendations", headers=h_a, json={"recommendation_type": "next_session"})
    assert rec.status_code == 201
    assert "Upper Chest" in rec.json()["recommendation"]["avoid_muscles"]

    chat = client.post("/api/v1/ai/chat", headers=h_a, json={"message": "What should I train next?"})
    assert chat.status_code == 200
    conv_id = chat.json()["conversation_id"]
    assert client.get(f"/api/v1/ai/conversations/{conv_id}/messages", headers=h_b).status_code == 404

    weekly = client.get("/api/v1/reports/weekly", headers=h_a)
    assert weekly.status_code == 200
    assert weekly.json()["completed_workouts"] == 1
    monthly = client.get("/api/v1/reports/monthly", headers=h_a)
    assert monthly.status_code == 200
    assert monthly.json()["completed_workouts"] == 1
