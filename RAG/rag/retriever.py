from langchain_core.documents import Document

from rag.vectorstore import get_vectorstore


def retrieve(query: str, k: int = 4) -> list[tuple[Document, float]]:
    """Return (chunk, cosine distance) pairs. Lower distance = more similar."""
    return get_vectorstore().similarity_search_with_score(query, k=k)