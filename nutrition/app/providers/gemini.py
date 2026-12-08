import json
import logging
import re
from dataclasses import asdict
from typing import Any

import httpx

from app.providers.base import GenerationContext, InvalidProviderOutput, ProviderUnavailable

logger = logging.getLogger("uvicorn.error")

API_ROOT = "https://generativelanguage.googleapis.com/v1beta/models"
PROMPT_VERSION = "synthetic-plan-v2"
SYSTEM_INSTRUCTION = (
    "Generate a JSON test draft for a synthetic meal-planning demo. "
    "Use exactly the supplied day count and slot list, with sequential day numbers starting at 1. "
    "Choose one or two different allowed food IDs per meal, with each food's permitted unit. "
    "Use each candidate's name and category to choose plausible meal combinations. "
    "Use the synthetic cuisine, budget and cooking time preferences as hints when present. "
    "Vary foods across days when the allowed candidates permit it. "
    "Use positive example quantities within the candidate's demo_max_quantity_by_unit. "
    "Apply the maximum for the chosen unit. Return only the object described by the schema. "
    "Do not add prose, medical guidance, nutrient values, labels, or citations."
)

SCHEMA_FIELDS = {
    "type", "required", "enum", "minItems", "maxItems", "minimum", "maximum",
    "additionalProperties",
}
STATUS_REASONS = {
    400: "request_rejected",
    401: "authentication",
    403: "authentication",
    404: "model_unavailable",
    429: "quota",
}


class GeminiInvalidOutput(InvalidProviderOutput):
    pass


class GeminiRequestError(ProviderUnavailable):
    def __init__(self, reason: str, status: int | None = None) -> None:
        super().__init__(reason)
        self.reason = reason
        self.status = status


def gemini_response_schema(
    schema: dict[str, Any], context: GenerationContext
) -> dict[str, Any]:
    definitions = schema.get("$defs", {})

    def simplify(node: dict[str, Any]) -> dict[str, Any]:
        if "$ref" in node:
            name = node["$ref"].removeprefix("#/$defs/")
            return simplify(definitions[name])

        result = {key: value for key, value in node.items() if key in SCHEMA_FIELDS}
        if "properties" in node:
            result["properties"] = {
                name: simplify(value) for name, value in node["properties"].items()
            }
        if "items" in node:
            result["items"] = simplify(node["items"])
        return result

    response = simplify(schema)
    days = response["properties"]["days"]
    days.update(minItems=context.day_count, maxItems=context.day_count)
    meals = days["items"]["properties"]["meals"]
    meals.update(minItems=len(context.slots), maxItems=len(context.slots))
    meals["items"]["properties"]["slot"]["enum"] = list(context.slots)
    ingredients = meals["items"]["properties"]["ingredients"]
    ingredients.update(maxItems=min(2, len(context.candidates)))
    return response


def reject_duplicate_keys(pairs: list[tuple[str, Any]]) -> dict[str, Any]:
    result = dict(pairs)
    if len(result) != len(pairs):
        raise GeminiInvalidOutput("Duplicate JSON field")
    return result


def reject_nonfinite_constant(_constant: str) -> None:
    raise GeminiInvalidOutput("Non-finite JSON value")


def parse_gemini_draft(response: httpx.Response) -> dict[str, object]:
    try:
        candidates = response.json()["candidates"]
        if not isinstance(candidates, list) or len(candidates) != 1:
            raise GeminiInvalidOutput("Expected one Gemini candidate")

        candidate = candidates[0]
        if candidate["finishReason"] != "STOP":
            raise GeminiInvalidOutput("Gemini output did not finish normally")

        parts = candidate["content"]["parts"]
        text = "".join(
            part["text"] for part in parts if not part.get("thought", False)
        )
        result = json.loads(
            text, object_pairs_hook=reject_duplicate_keys, parse_constant=reject_nonfinite_constant
        )
    except GeminiInvalidOutput:
        raise
    except (KeyError, TypeError, AttributeError, UnicodeError, json.JSONDecodeError):
        raise GeminiInvalidOutput("Invalid Gemini response envelope or JSON") from None

    if not isinstance(result, dict):
        raise GeminiInvalidOutput("Expected a JSON object")
    return result


class GeminiProvider:
    name = "gemini"
    prompt_version = PROMPT_VERSION

    def __init__(self, *, model: str, api_key: str, client: httpx.AsyncClient) -> None:
        if not re.fullmatch(r"gemini-[a-z0-9][a-z0-9.-]{0,63}", model):
            raise ValueError("Use a Gemini model ID from Google AI Studio")
        if not api_key.strip():
            raise ValueError("A Gemini API key is required")
        self.model = model
        self._api_key = api_key.strip()
        self._client = client

    async def generate(
        self, context: GenerationContext, schema: dict[str, object]
    ) -> dict[str, object]:
        body = {
            "systemInstruction": {"parts": [{"text": SYSTEM_INSTRUCTION}]},
            "contents": [{"role": "user", "parts": [{"text": json.dumps(asdict(context))}]}],
            "generationConfig": {
                "candidateCount": 1,
                "maxOutputTokens": 2048 if context.day_count == 1 else 8192,
                "responseMimeType": "application/json",
                "responseJsonSchema": gemini_response_schema(schema, context),
            },
        }
        try:
            response = await self._client.post(
                f"{API_ROOT}/{self.model}:generateContent",
                headers={"x-goog-api-key": self._api_key},
                json=body,
                follow_redirects=False,
            )
        except httpx.TimeoutException:
            logger.warning("Gemini request timed out")
            raise TimeoutError("Gemini request timed out") from None
        except httpx.RequestError as error:
            logger.warning("Gemini transport error: %s", type(error).__name__)
            raise GeminiRequestError("network") from None

        if not response.is_success:
            reason = STATUS_REASONS.get(response.status_code, "upstream")
            category = "unclassified"

            if response.status_code == 400:
                try:
                    error = response.json().get("error", {})
                    message = str(error.get("message", "")).lower()
                    details = error.get("details", [])
                    if "api key" in message or any(
                        isinstance(item, dict) and item.get("reason") == "API_KEY_INVALID"
                        for item in details
                    ):
                        category = "api_key"
                    elif "schema" in message or "too many states" in message:
                        category = "schema"
                except (AttributeError, TypeError, ValueError):
                    pass

            logger.warning(
                "Gemini rejected generation: HTTP %s (%s), category=%s, candidates=%s",
                response.status_code,
                reason,
                category,
                len(context.candidates),
            )
            raise GeminiRequestError(reason, response.status_code)
        return parse_gemini_draft(response)