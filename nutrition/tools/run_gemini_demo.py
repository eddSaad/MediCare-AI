import argparse
import asyncio
import getpass
import sys
import warnings

import httpx

from app.knowledge.datasets import FoodCatalog, load_food_catalog
from app.providers.base import CandidateIngredient, GenerationContext, RecommendationProvider
from app.providers.gemini import PROMPT_VERSION, GeminiProvider, GeminiRequestError
from app.providers.mock import MockProvider
from app.schemas.request import NutritionProfile
from app.validators.constraints import CandidateSelection, select_candidates
from app.validators.plan import DraftPlan, validate_draft

DEMO_FOOD_IDS = frozenset({"F001", "F002", "F005", "F006", "F007", "F009", "F019", "F020"})
DEMO_TIMEOUT_SECONDS = 30.0


def build_synthetic_demo() -> tuple[GenerationContext, CandidateSelection]:
    source = load_food_catalog()
    catalogue = FoodCatalog(
        catalog_version=source.catalog_version,
        foods=[food for food in source.foods if food.food_id in DEMO_FOOD_IDS],
    )
    if {food.food_id for food in catalogue.foods} != DEMO_FOOD_IDS:
        raise ValueError("Synthetic demo catalogue is incomplete")

    profile = NutritionProfile(allergy_status="NONE", dietary_restrictions=["VEGAN"])
    selection = select_candidates(profile, catalogue)
    if not selection.candidates:
        raise ValueError("Synthetic demo has no candidates")

    context = GenerationContext(
        day_count=1,
        slots=("breakfast", "lunch", "dinner"),
        candidates=tuple(
            CandidateIngredient(food_id=food.food_id, units=tuple(food.units))
            for food in selection.candidates
        ),
    )
    return context, selection


async def run_probe(provider: RecommendationProvider) -> tuple[int, int]:
    context, selection = build_synthetic_demo()
    raw = await asyncio.wait_for(
        provider.generate(context, DraftPlan.model_json_schema()), timeout=DEMO_TIMEOUT_SECONDS
    )
    plan = validate_draft(raw, context, selection)
    return len(plan), sum(len(day.meals) for day in plan)


def read_key() -> str:
    if not sys.stdin.isatty():
        raise ValueError("Run the live check in an interactive terminal")
    with warnings.catch_warnings():
        warnings.simplefilter("error", getpass.GetPassWarning)
        return getpass.getpass("Paste the Gemini API key (hidden): ").strip()


async def execute(live: bool, model: str | None) -> int:
    try:
        if live:
            api_key = read_key()
            async with httpx.AsyncClient(timeout=DEMO_TIMEOUT_SECONDS) as client:
                provider = GeminiProvider(model=model or "", api_key=api_key, client=client)
                days, meals = await run_probe(provider)
        else:
            provider = MockProvider()
            days, meals = await run_probe(provider)
    except GeminiRequestError as error:
        status = f" (HTTP {error.status})" if error.status else ""
        print(f"Gemini check failed: {error.reason}{status}", file=sys.stderr)
        return 1
    except TimeoutError:
        print("Gemini check timed out.", file=sys.stderr)
        return 1
    except (getpass.GetPassWarning, EOFError):
        print("Could not read the key with hidden input.", file=sys.stderr)
        return 1
    except (ValueError, OSError):
        print("Demo configuration or provider output was rejected.", file=sys.stderr)
        return 1

    mode = "live" if live else "offline"
    prompt_version = PROMPT_VERSION if live else "not_used"
    print(
        f"VALID provider={provider.name} model={provider.model} "
        f"days={days} meals={meals} mode={mode} prompt={prompt_version}"
    )
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate the isolated synthetic Gemini demo.")
    parser.add_argument("--live", action="store_true", help="Send one synthetic request to Google.")
    parser.add_argument("--model", help="Gemini model ID available for your AI Studio project.")
    args = parser.parse_args()
    if args.live != bool(args.model):
        parser.error("--live and --model must be supplied together")
    return asyncio.run(execute(args.live, args.model))


if __name__ == "__main__":
    raise SystemExit(main())
