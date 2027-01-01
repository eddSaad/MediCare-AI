from functools import lru_cache

from langchain_postgres import PGVector

from rag.config import settings
from rag.embeddings import DIMENSIONS, MODEL_NAME, get_embeddings


def collection_name() -> str:
    slug = MODEL_NAME.split("/")[-1].replace("multilingual-", "")  # e5-small
    return f"{settings.collection_name}__{slug}"


@lru_cache(maxsize=1)
def get_vectorstore(reset: bool = False) -> PGVector:
    return PGVector(
        embeddings=get_embeddings(),
        collection_name=collection_name(),
        connection=settings.connection_string,
        embedding_length=DIMENSIONS,
        use_jsonb=True,
        pre_delete_collection=reset,
        engine_args={"pool_pre_ping": True},  # the store outlives a database restart
    )