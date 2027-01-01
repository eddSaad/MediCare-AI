from functools import lru_cache

from langchain_core.language_models import BaseChatModel

from rag.config import settings


@lru_cache(maxsize=1)
def get_llm() -> BaseChatModel:
    if settings.llm_provider == "gemini":
        from langchain_google_genai import ChatGoogleGenerativeAI

        key = settings.llm_api_key.get_secret_value().strip()
        return ChatGoogleGenerativeAI(
            model=settings.llm_model,
            thinking_level="low",
            timeout=settings.llm_timeout_seconds,
            max_retries=1,
            **({"api_key": key} if key else {}),
        )

    if settings.llm_provider == "bedrock":
        from langchain_aws import ChatBedrockConverse

        return ChatBedrockConverse(
            model=settings.llm_model,
            region_name=settings.aws_region,
            temperature=0.1,
        )

    raise ValueError(f"Unknown LLM_PROVIDER: {settings.llm_provider}")