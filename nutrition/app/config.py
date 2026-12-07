from typing import Literal

from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8")

    app_env: Literal["development", "test", "production"] = "development"
    llm_provider: Literal["mock"] = "mock"
    synthetic_demo_enabled: bool = False
    synthetic_data_only: bool = True
    demo_assessment_max_age_days: int = Field(default=7, gt=0)
    llm_timeout_seconds: float = Field(default=60, gt=0, allow_inf_nan=False)
