from pathlib import Path

from pydantic import SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict
from dotenv import load_dotenv

ROOT = Path(__file__).resolve().parent.parent
load_dotenv(ROOT / ".env")
DOCKER_SECRETS = Path("/run/secrets")


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=ROOT / ".env",
        extra="ignore",
        hide_input_in_errors=True,
        secrets_dir=DOCKER_SECRETS if DOCKER_SECRETS.is_dir() else None,
    )

    rag_db_user: str = "rag"
    rag_db_password: str = "rag"
    rag_db_name: str = "rag"
    rag_db_host: str = "localhost"
    pgvector_port: int = 5433

    llm_provider: str = "gemini"
    llm_model: str = "gemini-3.5-flash-lite"
    # Docker secret. Empty outside Docker: the Gemini client then reads its own environment variable.
    llm_api_key: SecretStr = SecretStr("")
    llm_timeout_seconds: float = 30
    aws_region: str = "eu-west-3"

    docs_dir: Path = ROOT / "doc"
    collection_name: str = "diabetes_guide_2023"

    @property
    def connection_string(self) -> str:
        # SQLAlchemy-style URL, used by langchain-postgres
        return (
            f"postgresql+psycopg://{self.rag_db_user}:{self.rag_db_password}"
            f"@{self.rag_db_host}:{self.pgvector_port}/{self.rag_db_name}"
        )


settings = Settings()