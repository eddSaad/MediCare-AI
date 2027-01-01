from pathlib import Path
from pydantic_settings import BaseSettings, SettingsConfigDict
from dotenv import load_dotenv

ROOT = Path(__file__).resolve().parent.parent
load_dotenv(ROOT / ".env")


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=ROOT / ".env", extra="ignore")

    rag_db_user: str = "rag"
    rag_db_password: str = "rag"
    rag_db_name: str = "rag"
    rag_db_host: str = "localhost"
    pgvector_port: int = 5433

    llm_provider: str = "gemini"
    llm_model: str = "gemini-3.5-flash-lite"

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