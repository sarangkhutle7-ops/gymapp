"""API integration tests for Phase 2 muscles, exercise library, media provenance, and split planning."""

from __future__ import annotations

from fastapi.testclient import TestClient
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.models.planning import ExerciseMedia


def _register(client: TestClient, email: str, name: str = "Tester") -> str:
    res = client.post(
        "/api/v1/auth/register",
        json={"name": name, "email": email, "password": "Password123!"},
    )
    assert res.status_code == 201
    return res.json()["access_token"]


def _headers(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


def test_muscles_and_exercise_library_filtering_and_media_uniqueness(
    client: TestClient, db_session: Session
) -> None:
    muscles_res = client.get("/api/v1/muscles")
    assert muscles_res.status_code == 200
    groups = muscles_res.json()
    assert len(groups) == 24
    assert any(g["slug"] == "upper_chest" for g in groups)
    assert any(g["slug"] == "brachialis" for g in groups)

    # Muscle detail by slug
    uc_res = client.get("/api/v1/muscles/upper_chest")
    assert uc_res.status_code == 200
    assert any(ex["slug"] == "incline-dumbbell-press" for ex in uc_res.json()["exercises"])

    # Search & filter exercises
    home_res = client.get("/api/v1/exercises", params={"location": "home", "q": "push"})
    assert home_res.status_code == 200
    slugs = [item["slug"] for item in home_res.json()["items"]]
    assert "push-up" in slugs
    assert "barbell-bench-press" not in slugs  # barbell-bench-press is gym-only

    # Primary muscle filter distinguishes upper chest
    upper_res = client.get("/api/v1/exercises", params={"primary_muscle": "upper_chest"})
    assert upper_res.status_code == 200
    assert any(item["slug"] == "incline-dumbbell-press" for item in upper_res.json()["items"])

    # Exercise detail includes full guidance & licensed media
    detail_res = client.get("/api/v1/exercises/barbell-bench-press")
    assert detail_res.status_code == 200
    detail = detail_res.json()
    assert detail["starting_position"]
    assert detail["breathing_instructions"]
    assert len(detail["common_mistakes"]) >= 1
    assert len(detail["media"]) == 2
    assert all(m["license_spdx"] == "Unlicense" and m["attribution_text"] for m in detail["media"])

    # Verify zero duplicate media URLs across unrelated exercises
    media_rows = db_session.scalars(select(ExerciseMedia)).all()
    urls = [m.url for m in media_rows]
    assert len(urls) == len(set(urls))


def test_predefined_splits_custom_builder_and_isolation(client: TestClient) -> None:
    tok_a = _register(client, "split_a@example.com", "Athlete A")
    tok_b = _register(client, "split_b@example.com", "Athlete B")

    splits_res = client.get("/api/v1/workout-splits", headers=_headers(tok_a))
    assert splits_res.status_code == 200
    templates = splits_res.json()
    split_types = {s["split_type"] for s in templates}
    for expected in (
        "push_pull_legs",
        "upper_lower",
        "full_body",
        "bro_split",
        "arnold_split",
        "single_muscle",
        "double_muscle",
        "triple_muscle",
    ):
        assert expected in split_types

    # Activate Upper/Lower template -> clones into user-owned active split
    upper_lower = next(s for s in templates if s["split_type"] == "upper_lower")
    act_res = client.post(
        f"/api/v1/workout-splits/{upper_lower['id']}/activate",
        headers=_headers(tok_a),
    )
    assert act_res.status_code == 200
    activated = act_res.json()
    assert activated["is_active"] is True
    assert activated["is_template"] is False

    # Dashboard & current plan reflect active split
    plan_res = client.get("/api/v1/workout-plans/current", headers=_headers(tok_a))
    assert plan_res.status_code == 200
    assert plan_res.json()["active_split"]["id"] == activated["id"]

    dash_res = client.get("/api/v1/dashboard/summary", headers=_headers(tok_a))
    assert dash_res.status_code == 200
    assert "Upper / Lower (4-Day)" in dash_res.json()["todays_workout_title"]

    # Create custom split with intentional consecutive overlap -> returns validation warning
    ex_res = client.get("/api/v1/exercises", params={"q": "Bench Press"})
    bench_id = ex_res.json()["items"][0]["id"]

    custom_res = client.post(
        "/api/v1/workout-splits",
        headers=_headers(tok_a),
        json={
            "name": "My Custom 2-Day Chest Test",
            "split_type": "custom",
            "days_per_week": 2,
            "activate": True,
            "days": [
                {
                    "day_order": 1,
                    "name": "Chest Heavy",
                    "is_rest_day": False,
                    "muscle_group_slugs": ["chest"],
                    "exercises": [{"exercise_id": bench_id, "order_index": 0, "target_sets": 4, "target_reps": "6-8"}],
                },
                {
                    "day_order": 2,
                    "name": "Upper Chest Pump",
                    "is_rest_day": False,
                    "muscle_group_slugs": ["upper_chest"],
                    "exercises": [],
                },
            ],
        },
    )
    assert custom_res.status_code == 201
    custom = custom_res.json()
    assert custom["validation"]["has_warnings"] is True
    assert any(w["code"] == "consecutive_primary_overlap" for w in custom["validation"]["warnings"])

    # User B cannot update or delete User A's custom split
    forbid_put = client.put(
        f"/api/v1/workout-splits/{custom['id']}",
        headers=_headers(tok_b),
        json={"name": "Hijacked"},
    )
    assert forbid_put.status_code == 403

    # User A can rename & fix overlap by inserting rest day
    upd_res = client.put(
        f"/api/v1/workout-splits/{custom['id']}",
        headers=_headers(tok_a),
        json={
            "name": "My Spaced Custom Split",
            "days_per_week": 3,
            "days": [
                {"day_order": 1, "name": "Chest Heavy", "is_rest_day": False, "muscle_group_slugs": ["chest"], "exercises": []},
                {"day_order": 2, "name": "Recovery Rest", "is_rest_day": True, "muscle_group_slugs": [], "exercises": []},
                {"day_order": 3, "name": "Upper Chest Pump", "is_rest_day": False, "muscle_group_slugs": ["upper_chest"], "exercises": []},
            ],
        },
    )
    assert upd_res.status_code == 200
    assert upd_res.json()["validation"]["has_warnings"] is False

    del_res = client.delete(f"/api/v1/workout-splits/{custom['id']}", headers=_headers(tok_a))
    assert del_res.status_code == 204
