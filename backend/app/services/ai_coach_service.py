"""User-isolated AI recommendation and AI fitness coach conversation persistence service."""

from __future__ import annotations

import uuid
from datetime import datetime, timezone

from fastapi import HTTPException, status
from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from app.models.ai import AiConversation, AiMessage, AiRecommendation
from app.schemas.ai_reports import (
    AiChatResponse,
    AiConversationSummaryRead,
    AiMessageRead,
    AiRecommendationRead,
    StructuredRecommendationOutput,
)
from app.services.ai_context_builder import build_user_ai_context
from app.services.ai_provider import run_coach_chat, run_structured_recommendation


async def create_user_recommendation(
    db: Session,
    user_id: uuid.UUID,
    recommendation_type: str,
    focus_note: str | None,
) -> AiRecommendationRead:
    ctx = build_user_ai_context(db, user_id)
    provider_used, model_name, structured = await run_structured_recommendation(
        ctx, recommendation_type, focus_note
    )
    sanitized_ctx = {k: v for k, v in ctx.items() if not k.startswith("_")}
    ex_ids = [item.exercise_id for item in structured.suggested_exercises if item.exercise_id]

    row = AiRecommendation(
        user_id=user_id,
        recommendation_type=recommendation_type,
        provider_used=provider_used,
        model_name=model_name,
        input_context_json=sanitized_ctx,
        output_json=structured.model_dump(mode="json"),
        summary_text=structured.summary,
        referenced_session_ids_json=structured.referenced_session_ids,
        referenced_exercise_ids_json=ex_ids,
    )
    db.add(row)
    db.commit()
    db.refresh(row)

    return AiRecommendationRead(
        id=row.id,
        recommendation_type=row.recommendation_type,
        provider_used=row.provider_used,
        model_name=row.model_name,
        summary_text=row.summary_text,
        recommendation=structured,
        created_at=row.created_at,
    )


def list_recommendation_history(
    db: Session,
    user_id: uuid.UUID,
    limit: int = 20,
) -> list[AiRecommendationRead]:
    rows = db.scalars(
        select(AiRecommendation)
        .where(AiRecommendation.user_id == user_id)
        .order_by(AiRecommendation.created_at.desc())
        .limit(limit)
    ).all()
    return [
        AiRecommendationRead(
            id=r.id,
            recommendation_type=r.recommendation_type,
            provider_used=r.provider_used,
            model_name=r.model_name,
            summary_text=r.summary_text,
            recommendation=StructuredRecommendationOutput.model_validate(r.output_json),
            created_at=r.created_at,
        )
        for r in rows
    ]


async def process_coach_chat(
    db: Session,
    user_id: uuid.UUID,
    message_text: str,
    conversation_id: uuid.UUID | None,
) -> AiChatResponse:
    if conversation_id is not None:
        conv = db.scalar(
            select(AiConversation)
            .where(AiConversation.id == conversation_id, AiConversation.user_id == user_id)
            .options(selectinload(AiConversation.messages))
        )
        if conv is None:
            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail="Conversation not found",
            )
    else:
        conv = AiConversation(
            user_id=user_id,
            title=message_text.strip()[:80] or "Fitness Coach Chat",
        )
        db.add(conv)
        db.flush()
        conv = db.scalar(
            select(AiConversation)
            .where(AiConversation.id == conv.id)
            .options(selectinload(AiConversation.messages))
        )
        assert conv is not None

    history_payload = [
        {"role": m.role, "content": m.content}
        for m in sorted(conv.messages, key=lambda x: x.created_at)
    ]

    user_msg = AiMessage(
        conversation_id=conv.id,
        user_id=user_id,
        role="user",
        content=message_text.strip(),
        referenced_session_ids_json=[],
        citations_json=[],
    )
    db.add(user_msg)
    db.flush()

    ctx = build_user_ai_context(db, user_id)
    provider_used, _, reply_text, ref_ids, cites = await run_coach_chat(
        ctx, message_text.strip(), history_payload
    )

    assistant_msg = AiMessage(
        conversation_id=conv.id,
        user_id=user_id,
        role="assistant",
        content=reply_text,
        provider_used=provider_used,
        referenced_session_ids_json=ref_ids,
        citations_json=cites,
    )
    db.add(assistant_msg)
    conv.updated_at = datetime.now(timezone.utc)
    db.commit()
    db.refresh(assistant_msg)

    return AiChatResponse(
        conversation_id=conv.id,
        assistant_message=AiMessageRead(
            id=assistant_msg.id,
            role=assistant_msg.role,
            content=assistant_msg.content,
            provider_used=assistant_msg.provider_used,
            referenced_session_ids=assistant_msg.referenced_session_ids_json,
            citations=assistant_msg.citations_json,
            created_at=assistant_msg.created_at,
        ),
        suggested_followups=[
            "What should I train today?",
            "Which muscles have I neglected this week?",
            "Am I increasing my weekly training volume too quickly?",
            "Analyze my last seven days of workouts.",
        ],
        data_as_of=datetime.now(timezone.utc),
    )


def list_user_conversations(db: Session, user_id: uuid.UUID) -> list[AiConversationSummaryRead]:
    rows = db.scalars(
        select(AiConversation)
        .where(AiConversation.user_id == user_id)
        .order_by(AiConversation.updated_at.desc())
        .limit(30)
    ).all()
    return [
        AiConversationSummaryRead(id=r.id, title=r.title, updated_at=r.updated_at)
        for r in rows
    ]


def get_conversation_messages(
    db: Session,
    user_id: uuid.UUID,
    conversation_id: uuid.UUID,
) -> list[AiMessageRead]:
    conv = db.scalar(
        select(AiConversation)
        .where(AiConversation.id == conversation_id, AiConversation.user_id == user_id)
        .options(selectinload(AiConversation.messages))
    )
    if conv is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Conversation not found")

    return [
        AiMessageRead(
            id=m.id,
            role=m.role,
            content=m.content,
            provider_used=m.provider_used,
            referenced_session_ids=m.referenced_session_ids_json,
            citations=m.citations_json,
            created_at=m.created_at,
        )
        for m in sorted(conv.messages, key=lambda x: x.created_at)
    ]
