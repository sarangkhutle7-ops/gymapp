"""Phase 7 AI recommendations and AI coach conversation tables.

Revision ID: 0006_phase7_ai_and_reports
Revises: 0005_phase6_advanced_intelligence
Create Date: 2026-11-28
"""
from __future__ import annotations

from alembic import op
import sqlalchemy as sa

revision = "0006_phase7_ai_and_reports"
down_revision = "0005_phase6_advanced_intelligence"
branch_labels = None
depends_on = None


def upgrade() -> None:
    op.create_table(
        "ai_recommendations",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("recommendation_type", sa.String(length=48), nullable=False, server_default="next_session"),
        sa.Column("provider_used", sa.String(length=48), nullable=False),
        sa.Column("model_name", sa.String(length=80), nullable=True),
        sa.Column("input_context_json", sa.JSON(), nullable=False),
        sa.Column("output_json", sa.JSON(), nullable=False),
        sa.Column("summary_text", sa.Text(), nullable=False),
        sa.Column("referenced_session_ids_json", sa.JSON(), nullable=False),
        sa.Column("referenced_exercise_ids_json", sa.JSON(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_ai_rec_user_created", "ai_recommendations", ["user_id", "created_at"], unique=False)

    op.create_table(
        "ai_conversations",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("title", sa.String(length=160), nullable=False, server_default="Fitness Coach Chat"),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_ai_conv_user_updated", "ai_conversations", ["user_id", "updated_at"], unique=False)

    op.create_table(
        "ai_messages",
        sa.Column("id", sa.Uuid(as_uuid=True), primary_key=True, nullable=False),
        sa.Column("conversation_id", sa.Uuid(as_uuid=True), sa.ForeignKey("ai_conversations.id", ondelete="CASCADE"), nullable=False),
        sa.Column("user_id", sa.Uuid(as_uuid=True), sa.ForeignKey("users.id", ondelete="CASCADE"), nullable=False),
        sa.Column("role", sa.String(length=16), nullable=False),
        sa.Column("content", sa.Text(), nullable=False),
        sa.Column("provider_used", sa.String(length=48), nullable=True),
        sa.Column("referenced_session_ids_json", sa.JSON(), nullable=False),
        sa.Column("citations_json", sa.JSON(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_ai_msg_conv_created", "ai_messages", ["conversation_id", "created_at"], unique=False)
    op.create_index("ix_ai_msg_user", "ai_messages", ["user_id"], unique=False)


def downgrade() -> None:
    op.drop_index("ix_ai_msg_user", table_name="ai_messages")
    op.drop_index("ix_ai_msg_conv_created", table_name="ai_messages")
    op.drop_table("ai_messages")
    op.drop_index("ix_ai_conv_user_updated", table_name="ai_conversations")
    op.drop_table("ai_conversations")
    op.drop_index("ix_ai_rec_user_created", table_name="ai_recommendations")
    op.drop_table("ai_recommendations")
