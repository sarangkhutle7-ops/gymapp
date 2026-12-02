"""Phase 4 muscle stimulus, explainable recovery estimates, readiness, and rollups.

Revision ID: 0004_phase4_muscle_intelligence
Revises: 0003_phase3_workout_tracking
Create Date: 2026-11-28
"""
from __future__ import annotations

from alembic import op
import sqlalchemy as sa

revision = "0004_phase4_muscle_intelligence"
down_revision = "0003_phase3_workout_tracking"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "recovery_model_versions",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("version_tag", sa.String(length=32), nullable=False),
        sa.Column("is_active", sa.Boolean(), nullable=False, server_default=sa.true()),
        sa.Column("stimulus_config_json", sa.JSON(), nullable=False),
        sa.Column("recovery_config_json", sa.JSON(), nullable=False),
        sa.Column("notes", sa.Text(), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_recovery_model_versions_tag", "recovery_model_versions", ["version_tag"], unique=True)

    op.create_table(
        "muscle_stimulus_history",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("session_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_sessions.id", ondelete="CASCADE"), nullable=False),
        sa.Column("individual_muscle_id", sa.Uuid(as_uuid=True), sa.ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False),
        sa.Column("model_version_id", sa.Uuid(as_uuid=True), sa.ForeignKey("recovery_model_versions.id", ondelete="RESTRICT"), nullable=False),
        sa.Column("stimulus_score", sa.Float(), nullable=False),
        sa.Column("effective_sets", sa.Float(), nullable=False),
        sa.Column("primary_sets", sa.Float(), nullable=False, server_default="0"),
        sa.Column("secondary_sets", sa.Float(), nullable=False, server_default="0"),
        sa.Column("volume_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("avg_rir", sa.Float(), nullable=True),
        sa.Column("calculation_inputs_json", sa.JSON(), nullable=False),
        sa.Column("recorded_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_muscle_stimulus_session", "muscle_stimulus_history", ["session_id"], unique=False)
    op.create_index(
        "ix_muscle_stimulus_user_muscle_rec",
        "muscle_stimulus_history",
        ["user_id", "individual_muscle_id", "recorded_at"],
        unique=False,
    )

    op.create_table(
        "muscle_recovery_estimates",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("individual_muscle_id", sa.Uuid(as_uuid=True), sa.ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False),
        sa.Column("last_session_id", sa.Uuid(as_uuid=True), sa.ForeignKey("workout_sessions.id", ondelete="CASCADE"), nullable=False),
        sa.Column("model_version_id", sa.Uuid(as_uuid=True), sa.ForeignKey("recovery_model_versions.id", ondelete="RESTRICT"), nullable=False),
        sa.Column("trained_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("estimated_recovery_hours", sa.Float(), nullable=False),
        sa.Column("estimated_ready_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("latest_status", sa.String(length=32), nullable=False),
        sa.Column("calculation_inputs_json", sa.JSON(), nullable=False),
        sa.Column("formula_breakdown_json", sa.JSON(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_muscle_recovery_session", "muscle_recovery_estimates", ["last_session_id"], unique=False)
    op.create_index(
        "ix_muscle_recovery_user_muscle_ready",
        "muscle_recovery_estimates",
        ["user_id", "individual_muscle_id", "estimated_ready_at"],
        unique=False,
    )

    op.create_table(
        "muscle_readiness_assessments",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("individual_muscle_id", sa.Uuid(as_uuid=True), sa.ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False),
        sa.Column("recovery_estimate_id", sa.Uuid(as_uuid=True), sa.ForeignKey("muscle_recovery_estimates.id", ondelete="SET NULL"), nullable=True),
        sa.Column("soreness_level", sa.String(length=24), nullable=False),
        sa.Column("unusual_pain", sa.Boolean(), nullable=False, server_default=sa.false()),
        sa.Column("strength_status", sa.String(length=32), nullable=False),
        sa.Column("overall_fatigue", sa.String(length=32), nullable=False),
        sa.Column("warmup_assessment_passed", sa.Boolean(), nullable=True),
        sa.Column("computed_status", sa.String(length=40), nullable=False),
        sa.Column("rationale", sa.Text(), nullable=False),
        sa.Column("notes", sa.Text(), nullable=True),
        sa.Column("assessed_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index(
        "ix_muscle_readiness_user_muscle_at",
        "muscle_readiness_assessments",
        ["user_id", "individual_muscle_id", "assessed_at"],
        unique=False,
    )

    op.create_table(
        "muscle_training_history",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("individual_muscle_id", sa.Uuid(as_uuid=True), sa.ForeignKey("individual_muscles.id", ondelete="CASCADE"), nullable=False),
        sa.Column("training_date", sa.Date(), nullable=False),
        sa.Column("total_stimulus", sa.Float(), nullable=False, server_default="0"),
        sa.Column("total_volume_kg", sa.Float(), nullable=False, server_default="0"),
        sa.Column("working_sets", sa.Float(), nullable=False, server_default="0"),
        sa.Column("session_count", sa.Integer(), nullable=False, server_default="0"),
        sa.UniqueConstraint("user_id", "individual_muscle_id", "training_date", name="uq_user_muscle_date"),
    )
    op.create_index("ix_muscle_training_user_date", "muscle_training_history", ["user_id", "training_date"], unique=False)


def downgrade() -> None:
    op.drop_index("ix_muscle_training_user_date", table_name="muscle_training_history")
    op.drop_table("muscle_training_history")
    op.drop_index("ix_muscle_readiness_user_muscle_at", table_name="muscle_readiness_assessments")
    op.drop_table("muscle_readiness_assessments")
    op.drop_index("ix_muscle_recovery_user_muscle_ready", table_name="muscle_recovery_estimates")
    op.drop_index("ix_muscle_recovery_session", table_name="muscle_recovery_estimates")
    op.drop_table("muscle_recovery_estimates")
    op.drop_index("ix_muscle_stimulus_user_muscle_rec", table_name="muscle_stimulus_history")
    op.drop_index("ix_muscle_stimulus_session", table_name="muscle_stimulus_history")
    op.drop_table("muscle_stimulus_history")
    op.drop_index("ix_recovery_model_versions_tag", table_name="recovery_model_versions")
    op.drop_table("recovery_model_versions")
