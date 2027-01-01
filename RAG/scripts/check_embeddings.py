import sys

import numpy as np

from rag.cleaner import clean_documents
from rag.embeddings import DIMENSIONS, E5Embeddings
from rag.loader import load_pdf
from rag.splitter import split_documents

chunks = split_documents(clean_documents(load_pdf()))
emb = E5Embeddings()

vectors = np.array(emb.embed_documents([c.page_content for c in chunks]))
print("Vectors:", vectors.shape, "(expected dim:", DIMENSIONS, ")")

questions = sys.argv[1:] or [
    "Quelle activité physique recommander à un patient diabétique ?",
    "Que faut-il éviter lors de la prescription du traitement initial ?",
    "Comment réaliser une injection d'insuline ?",
]

for q in questions:
    scores = vectors @ np.array(emb.embed_query(q))  # cosine (vectors are normalized)
    print(f"\n### {q}")
    for i in scores.argsort()[::-1][:3]:
        c = chunks[i]
        print(f"  [{scores[i]:.3f}] chunk {c.metadata['chunk_id']}, page {c.metadata['page_number']}")
        print("   ", c.page_content[:150].replace("\n", " "), "...")