"""Add created_by_user_id and is_custom columns to exercises for user-created exercises.

Revision ID: 0007_custom_exercises
Revises: 0006_phase7_ai_and_reports
Create Date: 2026-12-13
"""
from __future__ import annotations

from alembic import op
import sqlalchemy as sa

revision = "0007_custom_exercises"
down_revision = "0006_phase7_ai_and_reports"
branch_labels = None
depends_on = None


def upgrade() -> None:
    with op.batch_alter_table("exercises", schema=None) as batch_op:
        batch_op.add_column(sa.Column("created_by_user_id", sa.Uuid(as_uuid=True), nullable=True))
        batch_op.add_column(
            sa.Column("is_custom", sa.Boolean(), nullable=False, server_default=sa.false())
        )
        batch_op.create_foreign_key(
            "fk_exercises_created_by_user",
            "users",
            ["created_by_user_id"],
            ["id"],
            ondelete="CASCADE",
        )
    op.create_index("ix_exercises_created_by_user", "exercises", ["created_by_user_id"], unique=False)


def downgrade() -> None:
    op.drop_index("ix_exercises_created_by_user", table_name="exercises")
    with op.batch_alter_table("exercises", schema=None) as batch_op:
        batch_op.drop_constraint("fk_exercises_created_by_user", type_="foreignkey")
        batch_op.drop_column("is_custom")
        batch_op.drop_column("created_by_user_id")
