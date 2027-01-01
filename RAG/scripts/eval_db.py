import json
from pathlib import Path

from rag.retriever import retrieve

K = 4
path = Path(__file__).resolve().parent.parent / "eval" / "questions.json"
items = json.loads(path.read_text(encoding="utf-8"))

hits, rr = 0, 0.0
for it in items:
    ranked = [d.metadata["page_number"] for d, _ in retrieve(it["q"], k=10)]
    expected = set(it["pages"])
    rank = next((r for r, p in enumerate(ranked, 1) if p in expected), None)
    ok = rank is not None and rank <= K
    hits += ok
    rr += 1 / rank if rank else 0
    print(f"{'OK  ' if ok else 'MISS'} rank={rank} | {it['q']} | expected={sorted(expected)} got={ranked[:K]}")

n = len(items)
print(f"\nhit@{K}: {hits}/{n} = {hits / n:.0%}   MRR@10: {rr / n:.2f}")