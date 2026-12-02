"""API integration tests for Phase 1 auth, profile, BMI history, equipment, and isolation."""

from __future__ import annotations

from fastapi.testclient import TestClient


def _auth_header(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


def test_health_endpoint(client: TestClient) -> None:
    res = client.get("/health")
    assert res.status_code == 200
    assert res.json()["status"] == "ok"


def test_register_login_refresh_and_logout_flow(client: TestClient) -> None:
    reg = client.post(
        "/api/v1/auth/register",
        json={"name": "Alex Carter", "email": "alex@example.com", "password": "StrongPassword123!"},
    )
    assert reg.status_code == 201
    tokens = reg.json()
    assert tokens["access_token"]
    assert tokens["refresh_token"]

    # Duplicate email returns 409
    dup = client.post(
        "/api/v1/auth/register",
        json={"name": "Alex Two", "email": "ALEX@example.com", "password": "StrongPassword123!"},
    )
    assert dup.status_code == 409

    # Wrong password rejected
    bad_login = client.post(
        "/api/v1/auth/login",
        json={"email": "alex@example.com", "password": "wrong"},
    )
    assert bad_login.status_code == 401

    # Valid login works
    login_res = client.post(
        "/api/v1/auth/login",
        json={"email": "alex@example.com", "password": "StrongPassword123!"},
    )
    assert login_res.status_code == 200
    refresh_tok = login_res.json()["refresh_token"]

    # Refresh rotation issues new pair and revokes old refresh token
    ref_res = client.post("/api/v1/auth/refresh", json={"refresh_token": refresh_tok})
    assert ref_res.status_code == 200
    new_refresh = ref_res.json()["refresh_token"]
    assert new_refresh != refresh_tok

    # Reusing rotated refresh token fails
    reuse_res = client.post("/api/v1/auth/refresh", json={"refresh_token": refresh_tok})
    assert reuse_res.status_code == 401

    # Logout revokes current refresh token
    out_res = client.post("/api/v1/auth/logout", json={"refresh_token": new_refresh})
    assert out_res.status_code == 204
    after_out = client.post("/api/v1/auth/refresh", json={"refresh_token": new_refresh})
    assert after_out.status_code == 401


def test_profile_onboarding_bmi_and_user_isolation(client: TestClient) -> None:
    # Register User A
    reg_a = client.post(
        "/api/v1/auth/register",
        json={"name": "User A", "email": "usera@example.com", "password": "Password123!"},
    )
    tok_a = reg_a.json()["access_token"]

    # Register User B
    reg_b = client.post(
        "/api/v1/auth/register",
        json={"name": "User B", "email": "userb@example.com", "password": "Password123!"},
    )
    tok_b = reg_b.json()["access_token"]

    # List available equipment
    eq_res = client.get("/api/v1/equipment")
    assert eq_res.status_code == 200
    assert any(item["slug"] == "barbell" for item in eq_res.json())

    # Update User A profile with onboarding details + equipment
    upd = client.put(
        "/api/v1/users/me",
        headers=_auth_header(tok_a),
        json={
            "age_years": 27,
            "height_cm": 180.0,
            "current_weight_kg": 81.0,
            "experience_level": "intermediate",
            "primary_goal": "muscle_gain",
            "target_weight_kg": 85.0,
            "workout_location": "gym",
            "preferred_duration_min": 65,
            "weekly_frequency": 4,
            "equipment_slugs": ["barbell", "dumbbell", "bench"],
            "onboarding_completed": True,
        },
    )
    assert upd.status_code == 200
    me_a = upd.json()
    assert me_a["bmi"] == 25.0
    assert me_a["bmi_category"] == "Overweight"
    assert me_a["onboarding_completed"] is True
    assert len(me_a["equipment"]) == 3

    # Log measurement with body fat method required check
    bad_bf = client.post(
        "/api/v1/users/body-measurements",
        headers=_auth_header(tok_a),
        json={"weight_kg": 80.5, "body_fat_pct": 16.0},
    )
    assert bad_bf.status_code == 422

    # Valid measurement entry
    good_bf = client.post(
        "/api/v1/users/body-measurements",
        headers=_auth_header(tok_a),
        json={
            "weight_kg": 79.2,
            "body_fat_pct": 15.8,
            "body_fat_method": "skinfold_calipers",
            "waist_cm": 81.0,
        },
    )
    assert good_bf.status_code == 201
    assert good_bf.json()["bmi"] == 24.44
    assert good_bf.json()["bmi_category"] == "Normal weight"

    # Dashboard summary reflects real persisted delta (79.2 - 81.0 = -1.8)
    dash_a = client.get("/api/v1/dashboard/summary", headers=_auth_header(tok_a))
    assert dash_a.status_code == 200
    dash_json = dash_a.json()
    assert dash_json["current_weight_kg"] == 79.2
    assert dash_json["weight_change_kg"] == -1.8
    assert dash_json["equipment_count"] == 3

    # User B must not see any of User A's measurements
    hist_b = client.get("/api/v1/users/body-measurements", headers=_auth_header(tok_b))
    assert hist_b.status_code == 200
    assert hist_b.json() == []
