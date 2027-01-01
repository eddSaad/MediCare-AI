import sys

from rag.loader import load_pdf

docs = load_pdf()
print(f"Pages loaded: {len(docs)}")

lengths = [len(d.page_content) for d in docs]
print(f"Total characters: {sum(lengths)}")
print(f"Min / max / avg per page: {min(lengths)} / {max(lengths)} / {sum(lengths) // len(lengths)}")

# Pages with almost no text (images, blank pages, scanned parts)
empty = [d.metadata["page_number"] for d in docs if len(d.page_content.strip()) < 100]
print(f"Pages with < 100 chars: {empty}")

# Dotted leaders (table of contents noise)
dotted = [d.metadata["page_number"] for d in docs if "......" in d.page_content]
print(f"Pages with dotted leaders: {dotted}")

# Look at specific pages: python -m scripts.inspect_pdf 30 31
for arg in sys.argv[1:]:
    n = int(arg)
    print(f"\n{'=' * 20} PAGE {n} {'=' * 20}")
    print(docs[n - 1].page_content)