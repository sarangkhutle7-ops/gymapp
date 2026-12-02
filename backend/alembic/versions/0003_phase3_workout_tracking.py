"""Phase 3 workout tracking, personal records, and sync idempotency tables.

Revision ID: 0003_phase3_workout_tracking
Revises: 0002_phase2_planning_exercises
Create Date: 2026-11-28
"""
from __future__ import annotations

from alembic import op
import sqlalchemy as sa

revision = "0003_phase3_workout_tracking"
down_revision = "0002_phase2_planning_exercises"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "workout_sessions",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("client_session_id", sa.String(length=64), nullable=True),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("split_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_splits.id", ondelete="SET NULL"), nullable=True),
        sa.Column("split_name_snapshot", sa.String(length=120), nullable=True),
        sa.Column("workout_day_name_snapshot", sa.String(length=120), nullable=False, server_default="Custom Workout"),
        sa.Column("status", sa.String(length=24), nullable=False, server_default="in_progress"),
        sa.Column("revision", sa.Integer(), nullable=False, server_default="1"),
        sa.Column("started_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("completed_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("duration_sec", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("total_volume_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("total_external_volume_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("total_sets", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("total_completed_sets", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("total_reps", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("sleep_hours_prior", sa.Float(), nullable=True),
        sa.Column("session_notes", sa.Text(), nullable=True),
        sa.Column("muscle_contributions_json", sa.JSON(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
        sa.UniqueConstraint("user_id", "client_session_id", name="uq_user_client_session"),
    )
    op.create_index("ix_workout_sessions_user_started", "workout_sessions", ["user_id", "started_at"], unique=False)

    op.create_table(
        "session_exercises",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("session_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_sessions.id", ondelete="CASCADE"), nullable=False),
        sa.Column("exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("exercises.id", ondelete="RESTRICT"), nullable=False),
        sa.Column("exercise_name_snapshot", sa.String(length=160), nullable=False),
        sa.Column("modality_snapshot", sa.String(length=32), nullable=False, server_default="weighted"),
        sa.Column("order_index", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("side", sa.String(length=16), nullable=False, server_default="bilateral"),
        sa.Column("exercise_volume_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("completed_sets", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("total_reps", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("estimated_1rm_kg", sa.Float(), nullable=True),
        sa.Column("notes", sa.Text(), nullable=True),
    )
    op.create_index("ix_session_exercises_session", "session_exercises", ["session_id"], unique=False)
    op.create_index("ix_session_exercises_exercise", "session_exercises", ["exercise_id"], unique=False)

    op.create_table(
        "workout_sets",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("session_exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("session_exercises.id", ondelete="CASCADE"), nullable=False),
        sa.Column("set_number", sa.Integer(), nullable=False),
        sa.Column("set_type", sa.String(length=24), nullable=False, server_default="working"),
        sa.Column("side", sa.String(length=16), nullable=False, server_default="bilateral"),
        sa.Column("weight_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("system_load_kg", sa.Float(), nullable=True),
        sa.Column("reps", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("duration_sec", sa.Integer(), nullable=True),
        sa.Column("distance_m", sa.Float(), nullable=True),
        sa.Column("rir", sa.Float(), nullable=True),
        sa.Column("rest_sec", sa.Integer(), nullable=True),
        sa.Column("is_completed", sa.Boolean(), nullable=False, server_default=sa.true()),
        sa.Column("notes", sa.Text(), nullable=True),
    )
    op.create_index("ix_workout_sets_ex", "workout_sets", ["session_exercise_id"], unique=False)

    op.create_table(
        "personal_records",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False),
        sa.Column("session_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_sessions.id", ondelete="CASCADE"), nullable=False),
        sa.Column("record_type", sa.String(length=32), nullable=False),
        sa.Column("value", sa.Float(), nullable=False),
        sa.Column("achieved_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_personal_records_user_ex_type", "personal_records", ["user_id", "exercise_id", "record_type"], unique=False)
    op.create_index("ix_personal_records_session", "personal_records", ["session_id"], unique=False)

    op.create_table(
        "idempotency_records",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("endpoint", sa.String(length=64), nullable=False),
        sa.Column("idempotency_key", sa.String(length=128), nullable=False),
        sa.Column("session_id", sa.Uuid(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.UniqueConstraint("user_id", "endpoint", "idempotency_key", name="uq_user_endpoint_idem"),
    )


def downgrade() -> None:
    op.drop_table("idempotency_records")
    op.drop_index("ix_personal_records_session", table_name="personal_records")
    op.drop_index("ix_personal_records_user_ex_type", table_name="personal_records")
    op.drop_table("personal_records")
    op.drop_index("ix_workout_sets_ex", table_name="workout_sets")
    op.drop_table("workout_sets")
    op.drop_index("ix_session_exercises_exercise", table_name="session_exercises")
    op.drop_index("ix_session_exercises_session", table_name="session_exercises")
    op.drop_table("session_exercises")
    op.drop_index("ix_workout_sessions_user_started", table_name="workout_sessions")
    op.drop_table("workout_sessions")
