"""SQLAlchemy ORM models."""

from app.models.advanced import (
    ExerciseSubstitution,
    FatigueAssessment,
    MuscleBalanceReport,
    ProgressiveOverloadHistory,
    TrainingLoadHistory,
)
from app.models.ai import AiConversation, AiMessage, AiRecommendation
from app.models.intelligence import (
    MuscleReadinessAssessment,
    MuscleRecoveryEstimate,
    MuscleStimulusHistory,
    MuscleTrainingHistory,
    RecoveryModelVersion,
)
from app.models.planning import (
    Exercise,
    ExerciseMedia,
    ExerciseMuscleMapping,
    IndividualMuscle,
    MuscleGroup,
    ScheduledExercise,
    ScheduledMuscle,
    UserCustomSplit,
    WorkoutDay,
    WorkoutSplit,
)
from app.models.user import (
    BodyMeasurement,
    Equipment,
    RefreshToken,
    User,
    UserEquipment,
    UserGoal,
    UserProfile,
)
from app.models.workout import (
    IdempotencyRecord,
    PersonalRecord,
    SessionExercise,
    WorkoutSession,
    WorkoutSet,
)

__all__ = [
    "AiConversation",
    "AiMessage",
    "AiRecommendation",
    "BodyMeasurement",
    "Equipment",
    "Exercise",
    "ExerciseMedia",
    "ExerciseMuscleMapping",
    "ExerciseSubstitution",
    "FatigueAssessment",
    "IdempotencyRecord",
    "IndividualMuscle",
    "MuscleBalanceReport",
    "MuscleGroup",
    "MuscleReadinessAssessment",
    "MuscleRecoveryEstimate",
    "MuscleStimulusHistory",
    "MuscleTrainingHistory",
    "PersonalRecord",
    "ProgressiveOverloadHistory",
    "RecoveryModelVersion",
    "RefreshToken",
    "ScheduledExercise",
    "ScheduledMuscle",
    "SessionExercise",
    "TrainingLoadHistory",
    "User",
    "UserCustomSplit",
    "UserEquipment",
    "UserGoal",
    "UserProfile",
    "WorkoutDay",
    "WorkoutSession",
    "WorkoutSet",
    "WorkoutSplit",
]
