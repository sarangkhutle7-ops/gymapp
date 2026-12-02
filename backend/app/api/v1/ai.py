"""Rate-limited, user-isolated AI recommendations and AI fitness coach endpoints."""

from __future__ import annotations

import uuid

from fastapi import APIRouter, Depends, Query, Request, status
from sqlalchemy.orm import Session

from app.api.deps import get_current_user, limiter
from app.db.session import get_db
from app.models.user import User
from app.schemas.ai_reports import (
    AiChatRequest,
    AiChatResponse,
    AiConversationSummaryRead,
    AiMessageRead,
    AiRecommendationRead,
    AiRecommendationRequest,
)
from app.services.ai_coach_service import (
    create_user_recommendation,
    get_conversation_messages,
    list_recommendation_history,
    list_user_conversations,
    process_coach_chat,
)

router = APIRouter(prefix="/ai", tags=["ai"])


@router.post("/recommendations", response_model=AiRecommendationRead, status_code=status.HTTP_201_CREATED)
@limiter.limit("15/minute")
async def generate_recommendations(
    request: Request,
    payload: AiRecommendationRequest,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> AiRecommendationRead:
    """Generate structured, recovery-aware workout recommendations for the authenticated user."""
    return await create_user_recommendation(
        db=db,
        user_id=current_user.id,
        recommendation_type=payload.recommendation_type,
        focus_note=payload.focus_note,
    )


@router.get("/recommendations/history", response_model=list[AiRecommendationRead])
def read_recommendation_history(
    limit: int = Query(default=20, ge=1, le=50),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[AiRecommendationRead]:
    """Return past AI recommendations strictly scoped to the authenticated user."""
    return list_recommendation_history(db, current_user.id, limit=limit)


@router.post("/chat", response_model=AiChatResponse)
@limiter.limit("20/minute")
async def chat_with_coach(
    request: Request,
    payload: AiChatRequest,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> AiChatResponse:
    """Interactive AI fitness coach grounded strictly in the authenticated user's history."""
    return await process_coach_chat(
        db=db,
        user_id=current_user.id,
        message_text=payload.message,
        conversation_id=payload.conversation_id,
    )


@router.get("/conversations", response_model=list[AiConversationSummaryRead])
def read_conversations(
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[AiConversationSummaryRead]:
    """List the authenticated user's AI coach conversations."""
    return list_user_conversations(db, current_user.id)


@router.get("/conversations/{conversation_id}/messages", response_model=list[AiMessageRead])
def read_conversation_messages(
    conversation_id: uuid.UUID,
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> list[AiMessageRead]:
    """Return messages for one conversation owned by the authenticated user."""
    return get_conversation_messages(db, current_user.id, conversation_id)
