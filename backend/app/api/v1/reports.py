"""Weekly and monthly analytics report endpoints."""

from __future__ import annotations

from datetime import date, datetime, timedelta, timezone

from fastapi import APIRouter, Depends, Query
from sqlalchemy.orm import Session

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.user import User
from app.schemas.ai_reports import MonthlyReportResponse, WeeklyReportResponse
from app.services.report_service import build_monthly_report, build_weekly_report

router = APIRouter(prefix="/reports", tags=["reports"])


@router.get("/weekly", response_model=WeeklyReportResponse)
def read_weekly_report(
    days: int = Query(default=7, ge=1, le=90),
    start_date: date | None = Query(default=None),
    end_date: date | None = Query(default=None),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> WeeklyReportResponse:
    """Return weekly (or custom range) workout, stimulus, recovery, and progression summary."""
    today = datetime.now(timezone.utc).date()
    e_date = end_date or today
    s_date = start_date or (e_date - timedelta(days=days - 1))
    return build_weekly_report(db, current_user.id, s_date, e_date)


@router.get("/monthly", response_model=MonthlyReportResponse)
def read_monthly_report(
    days: int = Query(default=30, ge=1, le=365),
    start_date: date | None = Query(default=None),
    end_date: date | None = Query(default=None),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> MonthlyReportResponse:
    """Return monthly (or 90d / custom range) weight, PR, consistency, and volume trends."""
    today = datetime.now(timezone.utc).date()
    e_date = end_date or today
    s_date = start_date or (e_date - timedelta(days=days - 1))
    return build_monthly_report(db, current_user.id, s_date, e_date)
