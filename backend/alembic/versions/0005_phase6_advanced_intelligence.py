"""Phase 6 progressive overload, muscle balance, training load, fatigue, and substitutions.

Revision ID: 0005_phase6_advanced_intelligence
Revises: 0004_phase4_muscle_intelligence
Create Date: 2026-11-28
"""
from __future__ import annotations

from alembic import op
import sqlalchemy as sa

revision = "0005_phase6_advanced_intelligence"
down_revision = "0004_phase4_muscle_intelligence"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "progressive_overload_history",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False),
        sa.Column("session_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_sessions.id", ondelete="CASCADE"), nullable=False),
        sa.Column("recorded_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("max_weight_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("best_reps", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("completed_sets", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("total_volume_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("estimated_1rm_kg", sa.Float(), nullable=True),
        sa.Column("avg_rir", sa.Float(), nullable=True),
        sa.Column("trend_status", sa.String(length=32), nullable=False, server_default="baseline"),
        sa.Column("recommendation_code", sa.String(length=40), nullable=False, server_default="maintain_load"),
        sa.Column("recommendation_text", sa.Text(), nullable=False),
    )
    op.create_index("ix_overload_user_ex_rec", "progressive_overload_history", ["user_id", "exercise_id", "recorded_at"], unique=False)
    op.create_index("ix_overload_session", "progressive_overload_history", ["session_id"], unique=False)

    op.create_table(
        "muscle_balance_reports",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("period_days", sa.Integer(), nullable=False, server_default="7"),
        sa.Column("generated_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("distribution_json", sa.JSON(), nullable=False),
    )
    op.create_index("ix_balance_user_gen", "muscle_balance_reports", ["user_id", "generated_at"], unique=False)

    op.create_table(
        "training_load_history",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("week_start_date", sa.Date(), nullable=False),
        sa.Column("workout_count", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("total_working_sets", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("total_volume_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("total_duration_sec", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("avg_rir", sa.Float(), nullable=True),
        sa.Column("acute_chronic_ratio", sa.Float(), nullable=True),
        sa.Column("workload_spike_pct", sa.Float(), nullable=True),
        sa.UniqueConstraint("user_id", "week_start_date", name="uq_user_week_load"),
    )
    op.create_index("ix_training_load_user_week", "training_load_history", ["user_id", "week_start_date"], unique=False)

    op.create_table(
        "fatigue_assessments",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("assessed_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("weekly_volume_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("weekly_sets", sa.Integer(), nullable=False, server_default="0"),
        sa.Column("avg_sleep_hours", sa.Float(), nullable=True),
        sa.Column("reported_fatigue", sa.String(length=32), nullable=True),
        sa.Column("reported_soreness", sa.String(length=32), nullable=True),
        sa.Column("spike_detected", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("fatigue_status", sa.String(length=40), nullable=False),
        sa.Column("recommendation", sa.Text(), nullable=False),
        sa.Column("disclaimer", sa.Text(), nullable=False),
    )
    op.create_index("ix_fatigue_user_assessed", "fatigue_assessments", ["user_id", "assessed_at"], unique=False)

    op.create_table(
        "exercise_substitutions",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False),
        sa.Column("substitute_exercise_id", sa.Uuid(as_uuid=True), sa.ForeignKey("exercises.id", ondelete="CASCADE"), nullable=False),
        sa.Column("similarity_score", sa.Float(), nullable=False),
        sa.Column("biomechanical_diff_notes", sa.Text(), nullable=False),
        sa.UniqueConstraint("exercise_id", "substitute_exercise_id", name="uq_ex_substitute"),
    )
    op.create_index("ix_exercise_substitutions_ex", "exercise_substitutions", ["exercise_id"], unique=False)


def downgrade() -> None:
    op.drop_index("ix_exercise_substitutions_ex", table_name="exercise_substitutions")
    op.drop_table("exercise_substitutions")
    op.drop_index("ix_fatigue_user_assessed", table_name="fatigue_assessments")
    op.drop_table("fatigue_assessments")
    op.drop_index("ix_training_load_user_week", table_name="training_load_history")
    op.drop_table("training_load_history")
    op.drop_index("ix_balance_user_gen", table_name="muscle_balance_reports")
    op.drop_table("muscle_balance_reports")
    op.drop_index("ix_overload_session", table_name="progressive_overload_history")
    op.drop_index("ix_overload_user_ex_rec", table_name="progressive_overload_history")
    op.drop_table("progressive_overload_history")
