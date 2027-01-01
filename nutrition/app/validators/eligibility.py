from dataclasses import dataclass
from datetime import datetime, timedelta
from typing import Literal

from app.schemas.request import RecommendationRequest

ScreeningOutcome = Literal[
    "SCREENING_PASSED", "GENERAL_ONLY", "REFERRED", "CLARIFICATION_REQUIRED"
]

MEDICAL_SCREENING_REASONS = {
    "diagnosed_diabetes": "DIAGNOSED_DIABETES",
    "hypoglycemia_risk_medication": "HYPOGLYCEMIA_RISK_MEDICATION",
    "pregnancy": "PREGNANCY",
    "kidney_disease": "KIDNEY_DISEASE",
    "eating_disorder": "EATING_DISORDER",
    "other_medical_condition": "OTHER_MEDICAL_CONDITION",
}

# ADA criteria, same values as LabTestType in the backend
DIABETES_HBA1C_PERCENT = 6.5
DIABETES_FASTING_GLUCOSE_MG_DL = 126


@dataclass(frozen=True)
class EligibilityDecision:
    outcome: ScreeningOutcome
    reason_codes: tuple[str, ...] = ()
    message_fr: str | None = None


def has_diabetes_range_labs(request: RecommendationRequest) -> bool:
    patient = request.patient
    if patient is None:
        return False
    return (patient.hba1c_percent or 0) >= DIABETES_HBA1C_PERCENT or (
        patient.fasting_glucose_mg_dl or 0
    ) >= DIABETES_FASTING_GLUCOSE_MG_DL


def assess_eligibility(
    request: RecommendationRequest,
    *,
    now: datetime,
    assessment_max_age: timedelta | None = None,
    allow_synthetic_demo: bool = False,
) -> EligibilityDecision:
    """Apply deterministic screening before any catalogue or provider step."""
    if now.utcoffset() is None:
        raise ValueError("now must be timezone-aware")
    if assessment_max_age is not None and assessment_max_age <= timedelta(0):
        raise ValueError("assessment_max_age must be positive")

    profile = request.nutrition_profile
    screening = profile.screening if profile is not None else None
    answers = screening.model_dump() if screening is not None else {}

    if answers.get("concerning_symptoms") == "yes":
        return EligibilityDecision(
            "REFERRED",
            ("CONCERNING_SYMPTOMS",),
            "Contactez un professionnel de santé pour évaluer vos symptômes. "
            "En cas d’urgence, contactez les services d’urgence locaux.",
        )

    medical_reasons = tuple(
        reason for field, reason in MEDICAL_SCREENING_REASONS.items()
        if answers.get(field) == "yes"
    )
    if medical_reasons:
        return EligibilityDecision(
            "REFERRED",
            medical_reasons,
            "Demandez l’avis d’un professionnel de santé avant de suivre un programme personnalisé.",
        )

    # The risk score ignores these lab values, so a LOW score must not hide them
    if has_diabetes_range_labs(request):
        return EligibilityDecision(
            "GENERAL_ONLY",
            ("DIABETES_RANGE_LAB_VALUES",),
            "Votre HbA1c ou votre glycémie à jeun est dans la zone du diabète. "
            "Consultez un médecin pour faire vérifier ce résultat. "
            "Aucun programme personnalisé n’est proposé avant son avis.",
        )

    if request.plan_type == "advice":
        return EligibilityDecision("GENERAL_ONLY", ("ADVICE_REQUESTED",))

    if not answers or "unknown" in answers.values():
        return EligibilityDecision(
            "CLARIFICATION_REQUIRED",
            ("SCREENING_INCOMPLETE",),
            "Confirmez les réponses au questionnaire avant de demander un programme personnalisé.",
        )

    if profile is None or profile.allergy_status == "UNKNOWN":
        return EligibilityDecision(
            "CLARIFICATION_REQUIRED",
            ("ALLERGY_STATUS_UNKNOWN",),
            "Confirmez vos allergies avant de demander un programme personnalisé.",
        )

    assessment = request.assessment
    if assessment is None:
        return EligibilityDecision("GENERAL_ONLY", ("ASSESSMENT_MISSING",))
    if assessment.preview or assessment.source == "static":
        return EligibilityDecision(
            "GENERAL_ONLY",
            ("ASSESSMENT_PREVIEW",),
            "Ce bilan ne contient pas de vrai score de risque. Il donne seulement des conseils généraux.",
        )
    if assessment.source == "synthetic" and not (
        request.data_mode == "synthetic" and allow_synthetic_demo
    ):
        return EligibilityDecision("GENERAL_ONLY", ("SYNTHETIC_DEMO_DISABLED",))
    if assessment.source == "remote" and request.data_mode != "real":
        return EligibilityDecision("GENERAL_ONLY", ("ASSESSMENT_PROVENANCE_MISMATCH",))
    if assessment.assessed_at is None or assessment.assessed_at > now or assessment.risk_label is None:
        return EligibilityDecision("GENERAL_ONLY", ("ASSESSMENT_INCOMPLETE",))
    if assessment_max_age is None:
        return EligibilityDecision("GENERAL_ONLY", ("ASSESSMENT_FRESHNESS_UNVERIFIED",))
    if now - assessment.assessed_at > assessment_max_age:
        return EligibilityDecision(
            "GENERAL_ONLY",
            ("ASSESSMENT_STALE",),
            "Ce bilan est trop ancien pour un programme personnalisé. Faites une nouvelle évaluation.",
        )
    if assessment.risk_label == "HIGH":
        return EligibilityDecision(
            "GENERAL_ONLY",
            ("HIGH_ASSESSMENT_RISK",),
            "Demandez à un professionnel de santé de vous expliquer le résultat du bilan.",
        )

    return EligibilityDecision("SCREENING_PASSED")
