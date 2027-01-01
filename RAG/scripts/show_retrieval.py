import sys

from rag.retriever import retrieve

q = " ".join(sys.argv[1:])
for rank, (d, dist) in enumerate(retrieve(q, k=6), 1):
    print(f"{rank}. chunk {d.metadata['chunk_id']} p.{d.metadata['page_number']} "
          f"dist={dist:.3f} | {d.page_content[:90]!r}") 