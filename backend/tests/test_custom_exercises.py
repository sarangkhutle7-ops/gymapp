"""Integration tests for user custom exercises, multi-user isolation, and 3D muscle map reflection."""

from __future__ import annotations

from fastapi.testclient import TestClient


def _register(client: TestClient, email: str, name: str = "Custom Athlete") -> str:
    reg = client.post(
        "/api/v1/auth/register",
        json={"name": name, "email": email, "password": "Password123!"},
    )
    assert reg.status_code == 201
    token = reg.json()["access_token"]
    client.put(
        "/api/v1/users/me",
        headers={"Authorization": f"Bearer {token}"},
        json={"height_cm": 175.0, "current_weight_kg": 75.0, "onboarding_completed": True},
    )
    return token


def test_custom_exercise_creation_isolation_and_3d_muscle_reflection(client: TestClient) -> None:
    tok_a = _register(client, "custom_a@example.com", "Athlete A")
    tok_b = _register(client, "custom_b@example.com", "Athlete B")
    h_a = {"Authorization": f"Bearer {tok_a}"}
    h_b = {"Authorization": f"Bearer {tok_b}"}

    # 1. Create custom exercise targeting brachialis (primary) & forearms (secondary)
    create_res = client.post(
        "/api/v1/exercises",
        headers=h_a,
        json={
            "name": "Cross-Body Pinwheel Curl",
            "description": "Custom dumbbell hammer curl variation emphasizing brachialis.",
            "category": "isolation",
            "modality": "unilateral",
            "difficulty": "intermediate",
            "location_support": "both",
            "equipment_slug": "dumbbell",
            "suggested_sets": "3",
            "suggested_reps": "10-12",
            "primary_muscle_slugs": ["brachialis"],
            "secondary_muscle_slugs": ["forearms"],
        },
    )
    assert create_res.status_code == 201, create_res.text
    created = create_res.json()
    assert created["is_custom"] is True
    assert created["name"] == "Cross-Body Pinwheel Curl"
    target_groups = {(t["muscle_group_slug"], t["role"]) for t in created["muscle_targets"]}
    assert ("brachialis", "primary") in target_groups
    assert ("forearms", "secondary") in target_groups

    ex_id = created["id"]

    # 2. Visible to User A in library & muscle detail, hidden from User B and anonymous callers
    list_a = client.get("/api/v1/exercises", headers=h_a, params={"q": "Pinwheel"}).json()
    assert any(item["id"] == ex_id and item["is_custom"] is True for item in list_a["items"])

    muscle_a = client.get("/api/v1/muscles/brachialis", headers=h_a).json()
    assert any(item["id"] == ex_id for item in muscle_a["exercises"])

    list_b = client.get("/api/v1/exercises", headers=h_b, params={"q": "Pinwheel"}).json()
    assert all(item["id"] != ex_id for item in list_b["items"])

    assert client.get(f"/api/v1/exercises/{ex_id}", headers=h_b).status_code == 404
    assert client.get(f"/api/v1/exercises/{ex_id}").status_code == 404

    # User B cannot schedule or log User A's private custom exercise
    bad_workout = client.post(
        "/api/v1/workouts",
        headers=h_b,
        json={
            "workout_day_name": "Unauthorized Custom",
            "exercises": [{"exercise_id": ex_id, "order_index": 0, "sets": []}],
        },
    )
    assert bad_workout.status_code == 400

    # 3. User A logs & completes a workout with the custom exercise -> reflects in 3D /muscle-map!
    workout = client.post(
        "/api/v1/workouts",
        headers=h_a,
        json={
            "workout_day_name": "Custom Arm Focus",
            "exercises": [
                {
                    "exercise_id": ex_id,
                    "order_index": 0,
                    "sets": [
                        {"set_number": 1, "set_type": "working", "weight_kg": 16.0, "reps": 10, "rir": 1.0, "is_completed": True},
                        {"set_number": 2, "set_type": "working", "weight_kg": 16.0, "reps": 10, "rir": 1.0, "is_completed": True},
                        {"set_number": 3, "set_type": "working", "weight_kg": 16.0, "reps": 10, "rir": 1.0, "is_completed": True},
                    ],
                }
            ],
        },
    )
    assert workout.status_code == 201, workout.text
    sess_id = workout.json()["id"]

    comp = client.post(f"/api/v1/workouts/{sess_id}/complete", headers=h_a, json={"duration_sec": 900})
    assert comp.status_code == 200

    mmap = client.get("/api/v1/muscle-map", headers=h_a, params={"period": "today"}).json()
    by_slug = {m["muscle_slug"]: m for m in mmap["muscles"]}
    assert by_slug["brachialis_left"]["visual_state"] == "recently_trained"
    assert by_slug["brachialis_left"]["stimulus_score"] > 0
    assert by_slug["forearms_left"]["visual_state"] == "recently_trained"
    assert by_slug["forearms_left"]["stimulus_score"] > 0
    assert by_slug["quadriceps_left"]["visual_state"] == "not_recently_trained"

    # 4. Deleting custom exercise referenced by logged workout is blocked (409); unused custom exercise can be deleted (204)
    del_used = client.delete(f"/api/v1/exercises/{ex_id}", headers=h_a)
    assert del_used.status_code == 409

    # Parent muscle group expansion ('chest' -> upper/middle/lower) + delete unused custom exercise
    unused_res = client.post(
        "/api/v1/exercises",
        headers=h_a,
        json={
            "name": "Custom Chest Plate Squeeze",
            "category": "isolation",
            "modality": "weighted",
            "difficulty": "beginner",
            "location_support": "both",
            "primary_muscle_slugs": ["chest"],
            "secondary_muscle_slugs": [],
        },
    )
    assert unused_res.status_code == 201
    unused = unused_res.json()
    chest_groups = {t["muscle_group_slug"] for t in unused["muscle_targets"]}
    assert {"upper_chest", "middle_chest", "lower_chest"}.issubset(chest_groups)

    assert client.delete(f"/api/v1/exercises/{unused['id']}", headers=h_b).status_code == 403
    assert client.delete(f"/api/v1/exercises/{unused['id']}", headers=h_a).status_code == 204
    assert client.delete("/api/v1/exercises/barbell-bench-press", headers=h_a).status_code == 403
