"""Phase 2 planning & exercise library tables.

Revision ID: 0002_phase2_planning_exercises
Revises: 0001_phase1_foundation
Create Date: 2026-11-28
"""
from __future__ import annotations

from alembic import op
import sqlalchemy as sa

revision = "0002_phase2_planning_exercises"
down_revision = "0001_phase1_foundation"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "muscle_groups",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("slug", sa.String(length=64), nullable=False),
        sa.Column("name", sa.String(length=120), nullable=False),
        sa.Column("parent_group_id", sa.Uuid(as_uuid=True), sa.ForeignKey("muscle_groups.id", ondelete="SET NULL"), nullable=True),
        sa.Column("display_order", sa.Integer(), nullable=False, server_default="0"),
    )
    op.create_index("ix_muscle_groups_slug", "muscle_groups", ["slug"], unique=True)

    op.create_table(
        "individual_muscles",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("muscle_group_id", sa.Uuid(as_uuid=True), sa.ForeignKey("muscle_groups.id", ondelete="CASCADE"), nullable=False),
        sa.Column("slug", sa.String(length=80), nullable=False),
        sa.Column("anatomical_name", sa.String(length=160), nullable=False),
        sa.Column("side", sa.String(length=16), nullable=False, server_default="bilateral"),
        sa.Column("mesh_node_name", sa.String(length=128), nullable=True),
        sa.Column("base_recovery_hours", sa.Integer(), nullable=False, server_default="48"),
        sa.Column("is_large_muscle", sa.Boolean(), nullable=False, server_default=sa.true()),
    )
    op.create_index("ix_individual_muscles_group", "individual_muscles", ["muscle_group_id"], unique=False)
    op.create_index("ix_individual_muscles_slug", "individual_muscles", ["slug"], unique=True)

    op.create_table(
        "exercises",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("slug", sa.String(length=120), nullable=False),
        sa.Column("name", sa.String(length=160), nullable=False),
        sa.Column("description", sa.Text(), nullable=False),
        sa.Column("category", sa.String(length=48), nullable=False),
        sa.Column("modality", sa.String(length=32), nullable=False, server_default="weighted"),
        sa.Column("difficulty", sa.String(length=32), nullable=False, server_default="intermediate"),
        sa.Column("location_support", sa.String(length=16), nullable=False, server_default="both"),
        sa.Column("equipment_id", sa.Uuid(as_uuid=True), sa.ForeignKey("equipment.id", ondelete="SET NULL"), nullable=True),
        sa.Column("starting_position", sa.Text(), nullable=False),
        sa.Column("movement_technique", sa.Text(), nullable=False),
        sa.Column("breathing_instructions", sa.Text(), nullable=False),
        sa.Column("common_mistakes_json", sa.JSON(), nullable=False),
        sa.Column("safety_considerations", sa.Text(), nullable=False),
        sa.Column("suggested_sets", sa.String(length=32), nullable=False, server_default="3-4"),
        sa.Column("suggested_reps", sa.String(length=32), nullable=False, server_default="8-12"),
        sa.Column("source_name", sa.String(length=64), nullable=False),
        sa.Column("license_spdx", sa.String(length=64), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_exercises_slug", "exercises", ["slug"], unique=True)
    op.create_index("ix_exercises_name", "exercises", ["name"], unique=False)
    op.create_index("ix_exercises_equipment_id", "exercises", ["equipment_id"], unique=False)
    op.create_index("ix_exercises_category_difficulty_loc", "exercises", ["category", "difficulty", "location_support"], unique=False)

    op.create_table(
        "exercise_muscle_mappings",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False),
        sa.Column("individual_muscle_id", sa.Uuid(as_uuid=True), sa.ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False),
        sa.Column("role", sa.String(length=24), nullable=False),
        sa.Column("contribution_weight", sa.Float(), nullable=False),
        sa.UniqueConstraint("exercise_id", "individual_muscle_id", "role", name="uq_exercise_muscle_role"),
    )
    op.create_index("ix_exercise_muscle_mappings_ex", "exercise_muscle_mappings", ["exercise_id"], unique=False)
    op.create_index("ix_exercise_muscle_mappings_m", "exercise_muscle_mappings", ["individual_muscle_id"], unique=False)

    op.create_table(
        "exercise_media",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False),
        sa.Column("media_type", sa.String(length=24), nullable=False),
        sa.Column("url", sa.String(length=512), nullable=False),
        sa.Column("caption", sa.String(length=200), nullable=True),
        sa.Column("display_order", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("source_name", sa.String(length=64), nullable=False),
        sa.Column("license_spdx", sa.String(length=64), nullable=False),
        sa.Column("attribution_text", sa.String(length=256), nullable=False),
        sa.Column("verified_at", sa.DateTime(timezone=True), nullable=False),
        sa.UniqueConstraint("exercise_id", "url", name="uq_exercise_media_url"),
    )
    op.create_index("ix_exercise_media_ex", "exercise_media", ["exercise_id"], unique=False)

    op.create_table(
        "workout_splits",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=True),
        sa.Column("name", sa.String(length=120), nullable=False),
        sa.Column("split_type", sa.String(length=48), nullable=False),
        sa.Column("days_per_week", sa.Integer(), nullable=False),
        sa.Column("description", sa.Text(), nullable=True),
        sa.Column("is_template", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("is_active", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_workout_splits_user_id", "workout_splits", ["user_id"], unique=False)
    op.create_index("ix_workout_splits_user_active", "workout_splits", ["user_id", "is_active"], unique=False)

    op.create_table(
        "user_custom_splits",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("base_split_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_splits.id", ondelete="SET NULL"), nullable=True),
        sa.Column("custom_split_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_splits.id", ondelete="CASCADE"), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_user_custom_splits_user", "user_custom_splits", ["user_id"], unique=False)

    op.create_table(
        "workout_days",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("split_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_splits.id", ondelete="CASCADE"), nullable=False),
        sa.Column("day_order", sa.Integer(), nullable=False),
        sa.Column("name", sa.String(length=120), nullable=False),
        sa.Column("is_rest_day", sa.Boolean(), nullable=False, server_default=sa.false()),
    )
    op.create_index("ix_workout_days_split", "workout_days", ["split_id"], unique=False)

    op.create_table(
        "scheduled_muscles",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("workout_day_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_days.id", ondelete="CASCADE"), nullable=False),
        sa.Column("muscle_group_id", sa.Uuid(as_uuid=True), sa.ForeignKey("muscle_groups.id", ondelete="CASCADE"), nullable=False),
        sa.UniqueConstraint("workout_day_id", "muscle_group_id", name="uq_day_muscle_group"),
    )
    op.create_index("ix_scheduled_muscles_day", "scheduled_muscles", ["workout_day_id"], unique=False)

    op.create_table(
        "scheduled_exercises",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("workout_day_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_days.id", ondelete="CASCADE"), nullable=False),
        sa.Column("exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False),
        sa.Column("order_index", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("target_sets", sa.Integer(), nullable=False, server_default="3"),
        sa.Column("target_reps", sa.String(length=32), nullable=False, server_default="8-12"),
    )
    op.create_index("ix_scheduled_exercises_day", "scheduled_exercises", ["workout_day_id"], unique=False)


def downgrade() -> None:
    op.drop_index("ix_scheduled_exercises_day", table_name="scheduled_exercises")
    op.drop_table("scheduled_exercises")
    op.drop_index("ix_scheduled_muscles_day", table_name="scheduled_muscles")
    op.drop_table("scheduled_muscles")
    op.drop_index("ix_workout_days_split", table_name="workout_days")
    op.drop_table("workout_days")
    op.drop_index("ix_user_custom_splits_user", table_name="user_custom_splits")
    op.drop_table("user_custom_splits")
    op.drop_index("ix_workout_splits_user_active", table_name="workout_splits")
    op.drop_index("ix_workout_splits_user_id", table_name="workout_splits")
    op.drop_table("workout_splits")
    op.drop_index("ix_exercise_media_ex", table_name="exercise_media")
    op.drop_table("exercise_media")
    op.drop_index("ix_exercise_muscle_mappings_m", table_name="exercise_muscle_mappings")
    op.drop_index("ix_exercise_muscle_mappings_ex", table_name="exercise_muscle_mappings")
    op.drop_table("exercise_muscle_mappings")
    op.drop_index("ix_exercises_category_difficulty_loc", table_name="exercises")
    op.drop_index("ix_exercises_equipment_id", table_name="exercises")
    op.drop_index("ix_exercises_name", table_name="exercises")
    op.drop_index("ix_exercises_slug", table_name="exercises")
    op.drop_table("exercises")
    op.drop_index("ix_individual_muscles_slug", table_name="individual_muscles")
    op.drop_index("ix_individual_muscles_group", table_name="individual_muscles")
    op.drop_table("individual_muscles")
    op.drop_index("ix_muscle_groups_slug", table_name="muscle_groups")
    op.drop_table("muscle_groups")
