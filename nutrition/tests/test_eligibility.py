import json
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest

from app.schemas.request import RecommendationRequest
from app.validators.eligibility import assess_eligibility

FIXTURE = Path(__file__).parent / "fixtures" / "recommendation_request.json"
NOW = datetime(2026, 12, 8, tzinfo=timezone.utc)
DEMO_POLICY = {
    "now": NOW,
    "assessment_max_age": timedelta(days=7),
    "allow_synthetic_demo": True,
}


@pytest.fixture
def payload():
    return json.loads(FIXTURE.read_text(encoding="utf-8"))


def evaluate(payload, **settings):
    request = RecommendationRequest.model_validate(payload)
    return assess_eligibility(request, **{**DEMO_POLICY, **settings})


def test_positive_symptom_takes_priority_even_for_advice(payload):
    payload["plan_type"] = "advice"
    payload["assessment"] = None
    screening = payload["nutrition_profile"]["screening"]
    screening.update(concerning_symptoms="yes", diagnosed_diabetes="yes")

    decision = evaluate(payload)

    assert decision.outcome == "REFERRED"
    assert decision.reason_codes == ("CONCERNING_SYMPTOMS",)
    assert "services d’urgence locaux" in decision.message_fr


@pytest.mark.parametrize(
    ("field", "reason_code"),
    [
        ("diagnosed_diabetes", "DIAGNOSED_DIABETES"),
        ("hypoglycemia_risk_medication", "HYPOGLYCEMIA_RISK_MEDICATION"),
        ("pregnancy", "PREGNANCY"),
        ("kidney_disease", "KIDNEY_DISEASE"),
        ("eating_disorder", "EATING_DISORDER"),
        ("other_medical_condition", "OTHER_MEDICAL_CONDITION"),
    ],
)
def test_medical_referral_takes_priority_over_missing_assessment(payload, field, reason_code):
    payload["assessment"] = None
    payload["nutrition_profile"]["screening"][field] = "yes"
    payload["nutrition_profile"].update(allergy_status="UNKNOWN", allergies=[])

    decision = evaluate(payload)

    assert decision.outcome == "REFERRED"
    assert decision.reason_codes == (reason_code,)


def test_advice_accepts_absent_optional_context(payload):
    payload.update(plan_type="advice", assessment=None, patient=None, nutrition_profile=None)

    decision = evaluate(payload)

    assert decision.outcome == "GENERAL_ONLY"
    assert decision.reason_codes == ("ADVICE_REQUESTED",)


def test_unknown_screening_is_not_treated_as_no(payload):
    payload["nutrition_profile"]["screening"]["kidney_disease"] = "unknown"

    decision = evaluate(payload)

    assert decision.outcome == "CLARIFICATION_REQUIRED"
    assert decision.reason_codes == ("SCREENING_INCOMPLETE",)


def test_unknown_allergy_requires_clarification(payload):
    payload["nutrition_profile"].update(allergy_status="UNKNOWN", allergies=[])

    decision = evaluate(payload)

    assert decision.outcome == "CLARIFICATION_REQUIRED"
    assert decision.reason_codes == ("ALLERGY_STATUS_UNKNOWN",)


@pytest.mark.parametrize(
    ("assessment_patch", "reason"),
    [
        (None, "ASSESSMENT_MISSING"),
        ({"preview": True, "risk_label": "HIGH"}, "ASSESSMENT_PREVIEW"),
        ({"source": "static", "risk_label": "HIGH"}, "ASSESSMENT_PREVIEW"),
        ({"source": "remote"}, "ASSESSMENT_PROVENANCE_MISMATCH"),
        ({"assessed_at": None}, "ASSESSMENT_INCOMPLETE"),
        ({"assessed_at": "2026-12-09T00:00:00Z"}, "ASSESSMENT_INCOMPLETE"),
        ({"assessed_at": "2026-11-30T00:00:00Z"}, "ASSESSMENT_STALE"),
        ({"risk_label": None}, "ASSESSMENT_INCOMPLETE"),
        ({"risk_label": "HIGH"}, "HIGH_ASSESSMENT_RISK"),
    ],
)
def test_unusable_or_high_assessments_return_general_only(payload, assessment_patch, reason):
    if assessment_patch is None:
        payload["assessment"] = None
    else:
        payload["assessment"].update(assessment_patch)

    decision = evaluate(payload)

    assert decision.outcome == "GENERAL_ONLY"
    assert decision.reason_codes == (reason,)


@pytest.mark.parametrize(
    ("settings", "reason"),
    [
        ({"allow_synthetic_demo": False}, "SYNTHETIC_DEMO_DISABLED"),
        ({"assessment_max_age": None}, "ASSESSMENT_FRESHNESS_UNVERIFIED"),
    ],
)
def test_request_flags_cannot_bypass_trusted_policy(payload, settings, reason):
    decision = evaluate(payload, **settings)

    assert decision.outcome == "GENERAL_ONLY"
    assert decision.reason_codes == (reason,)


def test_recent_low_risk_demo_can_proceed_to_catalogue_checks(payload):
    payload["assessment"].update(risk_label="LOW", probability=0.2)
    payload["assessment"]["assessed_at"] = (NOW - timedelta(days=7)).isoformat()

    decision = evaluate(payload)

    assert decision.outcome == "SCREENING_PASSED"
    assert decision.reason_codes == ()


@pytest.mark.parametrize(
    "settings",
    [{"now": datetime(2026, 12, 8)}, {"assessment_max_age": timedelta(0)}],
)
def test_invalid_trusted_policy_is_rejected(payload, settings):
    with pytest.raises(ValueError):
        evaluate(payload, **settings)
