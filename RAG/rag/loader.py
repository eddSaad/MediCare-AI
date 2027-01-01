from pathlib import Path

from langchain_community.document_loaders import PyPDFLoader
from langchain_core.documents import Document

from rag.config import settings


def load_pdf(path: Path | None = None) -> list[Document]:
    """Load the guide as one Document per page."""
    if path is None:
        pdfs = sorted(settings.docs_dir.glob("*.pdf"))
        if not pdfs:
            raise FileNotFoundError(f"No PDF found in {settings.docs_dir}")
        path = pdfs[0]

    docs = PyPDFLoader(str(path)).load()
    # PyPDFLoader gives metadata["page"] starting at 0; store a human page number
    for d in docs:
        d.metadata["page_number"] = d.metadata["page"] + 1
        d.metadata["source"] = path.name
    return docs