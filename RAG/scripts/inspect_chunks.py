import sys

from rag.cleaner import clean_documents
from rag.loader import load_pdf
from rag.splitter import split_documents

raw = load_pdf()
docs = clean_documents(raw)
chunks = split_documents(docs)

print(f"Pages: {len(raw)} -> kept {len(docs)}")
print(f"Chunks: {len(chunks)}")
sizes = [len(c.page_content) for c in chunks]
print(f"Chunk size min / max / avg: {min(sizes)} / {max(sizes)} / {sum(sizes) // len(sizes)}")
print(f"Chunks < 150 chars: {sum(s < 150 for s in sizes)}")

# Remaining decomposed accents or leftover hyphen breaks
print("Combining accents left:", sum("\u0301" in c.page_content for c in chunks))
print("'-\\n' left:", sum("-\n" in c.page_content for c in chunks))
print("\n--- Short chunks ---")
for c in chunks:
    if len(c.page_content) < 150:
        print(f"[chunk {c.metadata['chunk_id']}, page {c.metadata['page_number']}] {c.page_content!r}")

print("\n--- Leftover '-\\n' ---")
for c in chunks:
    if "-\n" in c.page_content:
        i = c.page_content.index("-\n")
        print(f"[chunk {c.metadata['chunk_id']}] ...{c.page_content[max(0, i-30):i+30]!r}...")
for arg in sys.argv[1:]:
    c = chunks[int(arg)]
    print(f"\n{'=' * 20} CHUNK {arg} (page {c.metadata['page_number']}) {'=' * 20}")
    print(c.page_content)