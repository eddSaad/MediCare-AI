from pathlib import Path
from typing import Literal, Self

from pydantic import Field, SecretStr, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


ProviderName = Literal["mock", "gemini"]
DOCKER_SECRETS = Path("/run/secrets")


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        hide_input_in_errors=True,
        secrets_dir=DOCKER_SECRETS if DOCKER_SECRETS.is_dir() else None,
    )

    app_env: Literal["development", "test", "production"] = "development"
    llm_provider: ProviderName = "mock"
    llm_model: str = ""
    llm_api_key: SecretStr = SecretStr("")
    synthetic_demo_enabled: bool = False
    synthetic_data_only: bool = True
    real_data_enabled: bool = False
    demo_assessment_max_age_days: int = Field(default=7, gt=0)
    llm_timeout_seconds: float = Field(default=60, gt=0, allow_inf_nan=False)

    @property
    def accepts_synthetic(self) -> bool:
        return self.synthetic_demo_enabled and (self.synthetic_data_only or self.real_data_enabled)

    @model_validator(mode="after")
    def validate_provider_settings(self) -> Self:
        if self.real_data_enabled and self.synthetic_data_only:
            raise ValueError("REAL_DATA_ENABLED requires SYNTHETIC_DATA_ONLY=false")
        if self.llm_provider == "gemini":
            if not self.accepts_synthetic and not self.real_data_enabled:
                raise ValueError("Gemini requires the synthetic demo or real data mode")
            if not self.llm_model.strip() or not self.llm_api_key.get_secret_value().strip():
                raise ValueError("Gemini requires LLM_MODEL and LLM_API_KEY")
        return self
