import json
from pathlib import Path

import numpy as np

from rag.cleaner import clean_documents
from rag.embeddings import MODEL_NAME, E5Embeddings
from rag.loader import load_pdf
from rag.splitter import split_documents

K = 4
path = Path(__file__).resolve().parent.parent / "eval" / "questions.json"
items = json.loads(path.read_text(encoding="utf-8"))

chunks = split_documents(clean_documents(load_pdf()))
emb = E5Embeddings()
vectors = np.array(emb.embed_documents([c.page_content for c in chunks]))

hits, rr = 0, 0.0
for it in items:
    scores = vectors @ np.array(emb.embed_query(it["q"]))
    order = scores.argsort()[::-1]
    ranked = [chunks[i].metadata["page_number"] for i in order[:10]]
    expected = set(it["pages"])
    rank = next((r for r, p in enumerate(ranked, 1) if p in expected), None)
    ok = rank is not None and rank <= K
    hits += ok
    rr += 1 / rank if rank else 0
    print(f"{'OK  ' if ok else 'MISS'} rank={rank} | {it['q']} | expected={sorted(expected)} got={ranked[:K]}")

n = len(items)
print(f"\nModel: {MODEL_NAME}\nhit@{K}: {hits}/{n} = {hits / n:.0%}   MRR@10: {rr / n:.2f}")