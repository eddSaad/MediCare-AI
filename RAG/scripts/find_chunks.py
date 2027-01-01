import sys

from rag.cleaner import clean_documents
from rag.loader import load_pdf
from rag.splitter import split_documents

chunks = split_documents(clean_documents(load_pdf()))
for kw in sys.argv[1:]:
    print(f"\n### {kw}")
    for c in chunks:
        text = c.page_content
        if kw.lower() in text.lower():
            i = text.lower().index(kw.lower())
            snippet = text[max(0, i - 60): i + 100].replace("\n", " ")
            print(f"  chunk {c.metadata['chunk_id']}, page {c.metadata['page_number']}: ...{snippet}...")