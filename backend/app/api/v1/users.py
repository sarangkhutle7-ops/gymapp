"""User profile, equipment selection, and body measurement routes."""

from __future__ import annotations

from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Query, status
from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from app.api.deps import get_current_user
from app.db.session import get_db
from app.engines.body_metrics import BMI_DISCLAIMER, calculate_bmi
from app.models.user import BodyMeasurement, Equipment, User, UserEquipment, UserGoal, UserProfile
from app.schemas.auth_user import (
    BodyMeasurementCreate,
    BodyMeasurementRead,
    EquipmentRead,
    EquipmentSelectionRequest,
    UserMeResponse,
    UserProfileUpdate,
)

router = APIRouter(tags=["users"])


def _build_user_me_response(db: Session, user: User) -> UserMeResponse:
    hydrated = db.scalar(
        select(User)
        .where(User.id == user.id)
        .options(
            selectinload(User.profile),
            selectinload(User.goals),
            selectinload(User.equipment_links).selectinload(UserEquipment.equipment),
        )
    )
    assert hydrated is not None
    profile = hydrated.profile
    if profile is None:
        profile = UserProfile(user_id=hydrated.id, name=hydrated.email.split("@")[0])
        db.add(profile)
        db.commit()
        db.refresh(profile)

    primary_goal = next((g for g in hydrated.goals if g.is_primary), None)
    bmi_val: float | None = None
    bmi_cat: str | None = None
    bmi_disc: str | None = None
    if profile.current_weight_kg and profile.height_cm:
        res = calculate_bmi(profile.current_weight_kg, profile.height_cm)
        bmi_val = res.bmi
        bmi_cat = res.category
        bmi_disc = res.disclaimer

    equipment_items = [
        EquipmentRead.model_validate(link.equipment)
        for link in sorted(hydrated.equipment_links, key=lambda l: l.equipment.name)
    ]

    return UserMeResponse(
        id=hydrated.id,
        email=hydrated.email,
        name=profile.name,
        date_of_birth=profile.date_of_birth,
        age_years=profile.age_years,
        gender=profile.gender,
        height_cm=profile.height_cm,
        current_weight_kg=profile.current_weight_kg,
        bmi=bmi_val,
        bmi_category=bmi_cat,
        bmi_disclaimer=bmi_disc,
        experience_level=profile.experience_level,
        primary_goal=primary_goal.goal_type if primary_goal else None,
        target_weight_kg=primary_goal.target_weight_kg if primary_goal else None,
        workout_location=profile.workout_location,
        preferred_duration_min=profile.preferred_duration_min,
        weekly_frequency=profile.weekly_frequency,
        onboarding_completed=profile.onboarding_completed,
        equipment=equipment_items,
    )


def _replace_user_equipment(db: Session, user: User, slugs: list[str]) -> None:
    clean_slugs = list(dict.fromkeys(s.strip().lower() for s in slugs if s.strip()))
    db.query(UserEquipment).filter(UserEquipment.user_id == user.id).delete()
    if not clean_slugs:
        return
    rows = db.scalars(select(Equipment).where(Equipment.slug.in_(clean_slugs))).all()
    found_slugs = {r.slug for r in rows}
    missing = [s for s in clean_slugs if s not in found_slugs]
    if missing:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Unknown equipment slugs: {', '.join(missing)}",
        )
    for row in rows:
        db.add(UserEquipment(user_id=user.id, equipment_id=row.id))


@router.get("/users/me", response_model=UserMeResponse)
def get_me(
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> UserMeResponse:
    """Return the authenticated user's profile, BMI, goals, and equipment."""
    return _build_user_me_response(db, current_user)


@router.put("/users/me", response_model=UserMeResponse)
def update_me(
    payload: UserProfileUpdate,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> UserMeResponse:
    """Update profile, fitness preferences, goal, and optionally selected equipment."""
    profile = db.get(UserProfile, current_user.id)
    if profile is None:
        profile = UserProfile(user_id=current_user.id, name=payload.name or "Athlete")
        db.add(profile)

    scalar_fields = (
        "name",
        "date_of_birth",
        "age_years",
        "gender",
        "height_cm",
        "current_weight_kg",
        "experience_level",
        "workout_location",
        "preferred_duration_min",
        "weekly_frequency",
        "onboarding_completed",
    )
    for field in scalar_fields:
        val = getattr(payload, field)
        if val is not None:
            setattr(profile, field, val.strip() if isinstance(val, str) else val)

    if payload.primary_goal is not None or payload.target_weight_kg is not None:
        existing_primary = db.scalar(
            select(UserGoal).where(UserGoal.user_id == current_user.id, UserGoal.is_primary.is_(True))
        )
        if existing_primary is None:
            db.add(
                UserGoal(
                    user_id=current_user.id,
                    goal_type=payload.primary_goal or "general_fitness",
                    is_primary=True,
                    target_weight_kg=payload.target_weight_kg,
                )
            )
        else:
            if payload.primary_goal is not None:
                existing_primary.goal_type = payload.primary_goal
            if payload.target_weight_kg is not None:
                existing_primary.target_weight_kg = payload.target_weight_kg

    if payload.equipment_slugs is not None:
        _replace_user_equipment(db, current_user, payload.equipment_slugs)

    # Record an initial/updated body measurement snapshot if weight was supplied during onboarding/edit
    if payload.current_weight_kg is not None:
        bmi_val: float | None = None
        bmi_cat: str | None = None
        bmi_disc: str | None = None
        if profile.height_cm:
            res = calculate_bmi(payload.current_weight_kg, profile.height_cm)
            bmi_val, bmi_cat, bmi_disc = res.bmi, res.category, res.disclaimer
        db.add(
            BodyMeasurement(
                user_id=current_user.id,
                recorded_at=datetime.now(timezone.utc),
                weight_kg=payload.current_weight_kg,
                height_cm_snapshot=profile.height_cm,
                bmi=bmi_val,
                bmi_category=bmi_cat,
                bmi_disclaimer=bmi_disc,
                notes="Profile update",
            )
        )

    db.commit()
    return _build_user_me_response(db, current_user)


@router.get("/equipment", response_model=list[EquipmentRead])
def list_equipment(
    location: str | None = Query(default=None),
    db: Session = Depends(get_db),
) -> list[EquipmentRead]:
    """List available gym and home equipment items."""
    stmt = select(Equipment).order_by(Equipment.category, Equipment.name)
    if location in ("gym", "home"):
        stmt = stmt.where(Equipment.location_type.in_([location, "both"]))
    rows = db.scalars(stmt).all()
    return [EquipmentRead.model_validate(r) for r in rows]


@router.put("/users/me/equipment", response_model=UserMeResponse)
def update_my_equipment(
    payload: EquipmentSelectionRequest,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> UserMeResponse:
    """Replace the user's available equipment list."""
    _replace_user_equipment(db, current_user, payload.equipment_slugs)
    db.commit()
    return _build_user_me_response(db, current_user)


@router.post(
    "/users/body-measurements",
    response_model=BodyMeasurementRead,
    status_code=status.HTTP_201_CREATED,
)
def add_body_measurement(
    payload: BodyMeasurementCreate,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> BodyMeasurementRead:
    """Log a new weight/body measurement entry and automatically compute BMI if height is set."""
    profile = db.get(UserProfile, current_user.id)
    height_cm = profile.height_cm if profile else None

    bmi_val: float | None = None
    bmi_cat: str | None = None
    bmi_disc: str | None = None
    if height_cm:
        res = calculate_bmi(payload.weight_kg, height_cm)
        bmi_val = res.bmi
        bmi_cat = res.category
        bmi_disc = res.disclaimer
    else:
        bmi_disc = BMI_DISCLAIMER

    if profile is not None:
        profile.current_weight_kg = payload.weight_kg

    entry = BodyMeasurement(
        user_id=current_user.id,
        recorded_at=payload.recorded_at or datetime.now(timezone.utc),
        weight_kg=payload.weight_kg,
        height_cm_snapshot=height_cm,
        bmi=bmi_val,
        bmi_category=bmi_cat,
        bmi_disclaimer=bmi_disc,
        body_fat_pct=payload.body_fat_pct,
        body_fat_method=payload.body_fat_method,
        chest_cm=payload.chest_cm,
        waist_cm=payload.waist_cm,
        hips_cm=payload.hips_cm,
        arm_left_cm=payload.arm_left_cm,
        arm_right_cm=payload.arm_right_cm,
        thigh_left_cm=payload.thigh_left_cm,
        thigh_right_cm=payload.thigh_right_cm,
        notes=payload.notes,
    )
    db.add(entry)
    db.commit()
    db.refresh(entry)
    return BodyMeasurementRead.model_validate(entry)


@router.get("/users/body-measurements", response_model=list[BodyMeasurementRead])
def list_body_measurements(
    limit: int = Query(default=50, ge=1, le=365),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[BodyMeasurementRead]:
    """Retrieve chronological body measurement & BMI history for the authenticated user."""
    rows = db.scalars(
        select(BodyMeasurement)
        .where(BodyMeasurement.user_id == current_user.id)
        .order_by(BodyMeasurement.recorded_at.desc())
        .limit(limit)
    ).all()
    return [BodyMeasurementRead.model_validate(r) for r in rows]
