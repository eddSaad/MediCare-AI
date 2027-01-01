from langchain_core.embeddings import Embeddings
from sentence_transformers import SentenceTransformer
from functools import lru_cache

MODEL_NAME = "intfloat/multilingual-e5-small"
DIMENSIONS = 384

class E5Embeddings(Embeddings):
    def __init__(self, model_name: str = MODEL_NAME):
        self.model = SentenceTransformer(model_name)

    def embed_documents(self, texts: list[str]) -> list[list[float]]:
        vecs = self.model.encode(
            [f"passage: {t}" for t in texts],
            normalize_embeddings=True,
            batch_size=16,
        )
        return vecs.tolist()

    def embed_query(self, text: str) -> list[float]:
        vec = self.model.encode(f"query: {text}", normalize_embeddings=True)
        return vec.tolist()



@lru_cache(maxsize=1)
def get_embeddings() -> E5Embeddings:
    return E5Embeddings()