from bisect import bisect_right

from langchain_core.documents import Document
from langchain_text_splitters import RecursiveCharacterTextSplitter

SEPARATORS = [
    "\nLES MESSAGES CLÉS",
    "\nLES CONSEILS",
    "\nERREURS À ÉVITER",
    "\n\n",
    "\n",
    ". ",
    " ",
    "",
]


def split_documents(
    docs: list[Document], chunk_size: int = 500, chunk_overlap: int = 80
) -> list[Document]:
    # 1. Merge pages, remembering where each page starts
    full_text, starts, pages = "", [], []
    for d in docs:
        starts.append(len(full_text))
        pages.append(d.metadata["page_number"])
        full_text += d.page_content + "\n" 

    # 2. Split once over the whole document
    splitter = RecursiveCharacterTextSplitter(
        chunk_size=chunk_size,
        chunk_overlap=chunk_overlap,
        separators=SEPARATORS,
        add_start_index=True,
    )
    base = docs[0].metadata
    chunks = splitter.create_documents([full_text], metadatas=[{"source": base["source"]}])

    # 3. Map each chunk back to the page where it starts
    for i, c in enumerate(chunks):
        idx = bisect_right(starts, c.metadata["start_index"]) - 1
        c.metadata["page_number"] = pages[idx]
        c.metadata["chunk_id"] = i
    return chunks