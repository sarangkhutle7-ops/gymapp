"""Deterministic muscle readiness assessment engine with strict pain & weakness overrides."""

from __future__ import annotations

from dataclasses import dataclass

READINESS_DISCLAIMER = (
    "Readiness checks support training decisions and are not a medical diagnosis. "
    "Consult a qualified healthcare professional if pain persists or worsens."
)


@dataclass(frozen=True)
class ReadinessInput:
    remaining_recovery_hours: float
    soreness_level: str  # none | mild | moderate | severe
    unusual_pain: bool
    strength_status: str  # normal | slightly_reduced | significantly_reduced
    overall_fatigue: str  # normal | slightly_tired | very_tired
    warmup_assessment_passed: bool | None = None
    recent_sessions_7d: int = 0


@dataclass(frozen=True)
class ReadinessResult:
    computed_status: str  # recovery_ongoing | readiness_uncertain | potentially_ready | avoid_demanding_training
    pain_or_weakness_override: bool
    suggest_warmup_check: bool
    rationale: str
    disclaimer: str = READINESS_DISCLAIMER


def assess_muscle_readiness(item: ReadinessInput) -> ReadinessResult:
    """Combine elapsed recovery window with soreness, pain, strength, and fatigue."""
    # Hard safety override: unusual pain, severe soreness, or significant weakness always wins
    if item.unusual_pain or item.strength_status == "significantly_reduced" or item.soreness_level == "severe":
        reasons: list[str] = []
        if item.unusual_pain:
            reasons.append("unusual pain reported")
        if item.strength_status == "significantly_reduced":
            reasons.append("significantly reduced strength")
        if item.soreness_level == "severe":
            reasons.append("severe soreness")
        return ReadinessResult(
            computed_status="avoid_demanding_training",
            pain_or_weakness_override=True,
            suggest_warmup_check=False,
            rationale=(
                f"Override triggered ({', '.join(reasons)}) regardless of recovery timer. "
                "Avoid demanding loading on this muscle and reassess after additional rest."
            ),
        )

    if item.remaining_recovery_hours > 6.0:
        return ReadinessResult(
            computed_status="recovery_ongoing",
            pain_or_weakness_override=False,
            suggest_warmup_check=False,
            rationale=(
                f"Approximately {item.remaining_recovery_hours:.1f}h remain in the estimated "
                "recovery window. Prioritize lower-overlap muscles or lighter technique work."
            ),
        )

    # Moderate fatigue/soreness/slight weakness -> uncertain unless a warm-up check cleared it
    uncertain_signals: list[str] = []
    if item.soreness_level == "moderate":
        uncertain_signals.append("moderate soreness")
    if item.strength_status == "slightly_reduced":
        uncertain_signals.append("slightly reduced strength")
    if item.overall_fatigue == "very_tired":
        uncertain_signals.append("high overall fatigue")
    if item.overall_fatigue == "slightly_tired" and item.recent_sessions_7d >= 3:
        uncertain_signals.append("accumulated weekly fatigue")

    if uncertain_signals:
        if item.warmup_assessment_passed is True and item.overall_fatigue != "very_tired":
            return ReadinessResult(
                computed_status="potentially_ready",
                pain_or_weakness_override=False,
                suggest_warmup_check=False,
                rationale=(
                    f"Initial uncertainty ({', '.join(uncertain_signals)}) was cleared by a "
                    "pain-free warm-up assessment. Proceed conservatively and monitor RIR."
                ),
            )
        return ReadinessResult(
            computed_status="readiness_uncertain",
            pain_or_weakness_override=False,
            suggest_warmup_check=True,
            rationale=(
                f"Estimated window is near completion, but signals ({', '.join(uncertain_signals)}) "
                "indicate uncertain readiness. Perform a light warm-up set before deciding."
            ),
        )

    return ReadinessResult(
        computed_status="potentially_ready",
        pain_or_weakness_override=False,
        suggest_warmup_check=False,
        rationale=(
            "Estimated recovery window has elapsed with no pain, normal strength, and manageable fatigue. "
            "Potentially ready for training (actual physiological recovery cannot be directly measured)."
        ),
    )
