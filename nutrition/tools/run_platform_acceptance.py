"""Exercise the local Spring Nutrition contract with short-lived synthetic accounts."""

import argparse
import json
import ssl
from datetime import datetime, timezone
from http.client import HTTPConnection, HTTPException, HTTPSConnection
from pathlib import Path
from time import perf_counter
from urllib.parse import urlsplit
from uuid import uuid4

PLANS = "/api/nutrition/plans"
PROFILE = "/api/nutrition/profile"
ASSESSMENTS = "/api/assessments"
ACCOUNT = "/api/account"
PROFILE_DATA = {
    "objectives": ["BALANCED", "PREVENTION"],
    "allergyStatus": "DECLARED",
    "allergies": ["PEANUT"],
    "dietaryRestrictions": ["HALAL"],
    "dislikedFoods": [],
    "budgetLevel": "LOW",
    "cuisine": "moroccan",
    "cookingTimeMinutes": 30,
    "mealsPerDay": 3,
    "screening": {
        "diagnosedDiabetes": "no",
        "pregnancy": "unknown",
        "kidneyDisease": "no",
        "eatingDisorder": "no",
        "hypoglycemiaRiskMedication": "no",
        "concerningSymptoms": "no",
        "otherMedicalCondition": "no",
    },
}
ASSESSMENT_DATA = {
    "age": 43, "gender": "MALE", "educationLevel": "UNIVERSITY_DEGREE",
    "heightCm": 178, "weightKg": 84, "waistCm": 95, "hipCm": 99,
    "toldHighBloodPressure": True, "toldHighCholesterol": False,
    "takingCholesterolMedication": False, "sleepHours": 7.5,
    "everSmoked": True, "currentSmoking": "NOT_AT_ALL",
    "vigorousActivityFrequency": 3, "vigorousActivityUnit": "WEEK", "vigorousActivityMinutes": 45,
    "hba1c": 5.6, "fastingGlucose": 113,
}


class AcceptanceFailure(Exception):
    """Description of a failed check, without session or response data."""


def require(condition, message):
    if not condition:
        raise AcceptanceFailure(message)


def connect(target):
    """A target is a local port, or an HTTPS host with the certificates to trust."""
    if isinstance(target, int):
        return HTTPConnection("127.0.0.1", target, timeout=75)
    host, context = target
    return HTTPSConnection(host, timeout=75, context=context)


def call(target, method, path, expected, *, token=None, body=None, decode=True):
    headers = {"Authorization": f"Bearer {token}"} if token else {}
    if body is not None:
        headers["Content-Type"] = "application/json"
    connection = connect(target)
    try:
        connection.request(method, path, body=json.dumps(body) if body is not None else None, headers=headers)
        with connection.getresponse() as response:
            raw = response.read()
            if response.status != expected:
                raise AcceptanceFailure(f"{method} {path}: expected HTTP {expected}, received {response.status}")
            return json.loads(raw) if decode and raw else None
    except (OSError, HTTPException) as error:
        raise AcceptanceFailure(f"{method} {path}: {type(error).__name__}") from error
    finally:
        connection.close()


def verify_meals(result, days, catalogue):
    recommendation = result["recommendation"]
    require(recommendation["status"] == "VALID" and recommendation["saved"], "Expected a saved valid plan.")
    require(recommendation["syntheticDemo"] and recommendation["provider"] == "mock", "Expected a mock plan.")
    require([day["day"] for day in recommendation["days"]] == list(range(1, days + 1)), "Unexpected day sequence.")
    require(bool(result["provenance"]["generatedAt"]), "Missing generation timestamp.")
    for day in recommendation["days"]:
        meals = day["meals"]
        require(len(meals) == 3 and {m["slot"] for m in meals} == {"breakfast", "lunch", "dinner"},
                "Unexpected meal slots.")
        for meal in meals:
            require(bool(meal["ingredients"]), "A meal has no ingredients.")
            for ingredient in meal["ingredients"]:
                food = catalogue.get(ingredient["foodId"])
                require(food is not None, "Ingredient code is missing from the catalogue.")
                require("PEANUT" not in food["allergens"], "A fixture allergen appears in the returned plan.")
                require(ingredient["quantity"] > 0 and ingredient["unit"] in food["units"],
                        "Unexpected quantity or unit.")


def run(backend, frontend, source_commit):
    checks = []
    tokens = []
    step_started = perf_counter()
    active_step = "load_fixture"

    def start(name):
        nonlocal active_step, step_started
        active_step, step_started = name, perf_counter()

    def passed():
        checks.append({"name": active_step, "passed": True, "elapsed_ms": round((perf_counter() - step_started) * 1000, 1)})

    def api(method, path, status, **kwargs):
        return call(backend, method, path, status, **kwargs)

    def register():
        suffix = uuid4().hex
        response = api("POST", "/api/auth/register", 201, body={
            "email": f"nutrition-acceptance+{suffix}@example.test",
            "password": f"Test-{suffix}-83",
        })
        token = response["token"]
        require(isinstance(token, str) and bool(token), "Registration did not return a session.")
        tokens.append(token)
        return token

    try:
        catalogue_file = Path(__file__).resolve().parents[1] / "app" / "knowledge" / "food_catalog.json"
        catalogue = {food["food_id"]: food for food in json.loads(catalogue_file.read_text(encoding="utf-8"))["foods"]}
        passed()

        start("frontend_route_and_guest_access")
        call(frontend, "GET", "/nutrition", 200, decode=False)
        api("GET", PROFILE, 401, decode=False)
        api("GET", PLANS, 401, decode=False)
        passed()

        start("create_two_synthetic_accounts")
        owner = register()
        other = register()
        require(owner != other, "The synthetic accounts returned the same session.")
        passed()

        start("save_profile_and_preserve_unknown")
        initial = api("GET", PROFILE, 200, token=owner)
        require(initial["configured"] is False and initial["version"] == 0, "Expected an empty profile.")
        saved = api("PUT", PROFILE, 200, token=owner, body={"version": 0, "profile": PROFILE_DATA})
        version = saved["version"]
        require(saved["configured"] and version == 1, "Expected the first profile revision.")
        readback = api("GET", PROFILE, 200, token=owner)
        require(readback["profile"]["screening"]["pregnancy"] == "unknown", "Unknown screening was changed.")
        require(api("GET", PROFILE, 200, token=other)["configured"] is False, "Profiles crossed account boundaries.")
        # Plans now use this profile, and an unknown answer blocks them
        profile_data = {**PROFILE_DATA, "screening": {**PROFILE_DATA["screening"], "pregnancy": "no"}}
        version = api("PUT", PROFILE, 200, token=owner, body={"version": version, "profile": profile_data})["version"]
        passed()

        start("create_assessment_and_check_ownership")
        assessment = api("POST", ASSESSMENTS, 201, token=owner, body=ASSESSMENT_DATA)
        require(assessment["preview"] is False, "This acceptance run expects ML_MODE=remote.")
        assessment_id = assessment["id"]
        api("GET", f"{ASSESSMENTS}/{assessment_id}", 404, token=other)
        passed()

        def generate(token, plan_type, status, profile_version=version):
            return api("POST", PLANS, status, token=token, body={
                "assessmentId": assessment_id, "planType": plan_type, "profileVersion": profile_version,
            })

        start("reject_foreign_assessment_and_stale_version")
        generate(other, "daily", 404)
        stale = generate(owner, "daily", 409, profile_version=version + 1)
        require(stale["error"]["code"] == "nutrition_profile_version_conflict", "Expected a profile conflict.")
        passed()

        start("general_advice_is_not_saved")
        advice = generate(owner, "advice", 200)
        require(advice["plan"] is None and advice["recommendation"]["status"] == "GENERAL_ONLY"
                and advice["recommendation"]["saved"] is False, "Advice was incorrectly treated as a saved plan.")
        require(api("GET", PLANS, 200, token=owner)["totalItems"] == 0, "Advice appeared in history.")
        passed()

        start("generate_daily_and_weekly_plans")
        daily = generate(owner, "daily", 201)
        weekly = generate(owner, "weekly", 201)
        verify_meals(daily, 1, catalogue)
        verify_meals(weekly, 7, catalogue)
        daily_id, weekly_id = daily["plan"]["id"], weekly["plan"]["id"]
        require(daily_id != weekly_id and weekly["plan"]["profileVersion"] == version, "Invalid saved plan metadata.")
        passed()

        start("page_history_and_isolate_plan_access")
        first_page = api("GET", f"{PLANS}?page=0&size=1", 200, token=owner)
        require(first_page["totalItems"] == 2 and first_page["items"][0]["id"] == weekly_id,
                "History did not return the newest plan first.")
        second_page = api("GET", f"{PLANS}?page=1&size=1", 200, token=owner)
        require(second_page["items"][0]["id"] == daily_id, "History pagination did not return the daily plan.")
        require(api("GET", PLANS, 200, token=other)["totalItems"] == 0, "History crossed account boundaries.")
        api("GET", f"{PLANS}/{weekly_id}", 404, token=other)
        api("DELETE", f"{PLANS}/{weekly_id}", 404, token=other)
        verify_meals(api("GET", f"{PLANS}/{weekly_id}", 200, token=owner), 7, catalogue)
        passed()

        start("mark_plan_stale_after_profile_update")
        api("PUT", PROFILE, 200, token=owner, body={
            "version": version, "profile": {**profile_data, "cookingTimeMinutes": 45},
        })
        detail = api("GET", f"{PLANS}/{weekly_id}", 200, token=owner)
        require(detail["plan"]["stale"] is True, "Saved plan did not become stale after the profile changed.")
        passed()

        start("delete_an_owned_plan")
        api("DELETE", f"{PLANS}/{weekly_id}", 204, token=owner)
        api("GET", f"{PLANS}/{weekly_id}", 404, token=owner)
        history = api("GET", PLANS, 200, token=owner)
        require(history["totalItems"] == 1 and history["items"][0]["id"] == daily_id,
                "History did not remove only the deleted plan.")
        passed()

    except AcceptanceFailure as error:
        checks.append({"name": active_step, "passed": False, "error": str(error)})
    except (KeyError, TypeError, IndexError, ValueError, OSError) as error:
        checks.append({"name": active_step, "passed": False, "error": f"Invalid fixture or API response: {type(error).__name__}"})
    finally:
        for index, token in enumerate(reversed(tokens), start=1):
            start(f"cleanup_synthetic_account_{index}")
            try:
                api("DELETE", ACCOUNT, 204, token=token, decode=False)
                passed()
            except AcceptanceFailure as error:
                checks.append({"name": active_step, "passed": False, "error": str(error)})

    return {
        "backend": backend if isinstance(backend, int) else backend[0],
        "frontend": frontend if isinstance(frontend, int) else frontend[0],
        "source_commit": source_commit, "run_at_utc": datetime.now(timezone.utc).isoformat(),
        "checks": checks, "passed": all(check["passed"] for check in checks),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--backend-port", type=int, default=18080)
    parser.add_argument("--frontend-port", type=int, default=13000)
    parser.add_argument("--base-url", help="HTTPS address of a complete platform, instead of the two ports")
    parser.add_argument("--ca-file", help="Certificate authority to trust for --base-url")
    parser.add_argument("--source-commit", help="Commit SHA of the platform under test")
    args = parser.parse_args()
    if not all(1 <= port <= 65535 for port in (args.backend_port, args.frontend_port)):
        parser.error("ports must be between 1 and 65535")
    backend, frontend = args.backend_port, args.frontend_port
    if args.base_url:
        url = urlsplit(args.base_url)
        if url.scheme != "https" or not url.netloc:
            parser.error("--base-url must look like https://example.test")
        backend = frontend = (url.netloc, ssl.create_default_context(cafile=args.ca_file))
    report = run(backend, frontend, args.source_commit)
    print(json.dumps(report, indent=2, ensure_ascii=True))
    return 0 if report["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
