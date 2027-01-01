import re
import unicodedata

from langchain_core.documents import Document

# Pages to skip entirely: table of contents + near-empty pages
MIN_CHARS = 100

HEADER_PATTERNS = [
    r"^Guide destiné aux Professionnels de Santé\s*$",
    r"^Education thérapeutique des diabétiques\s*$",
    r"^\d{1,3}\s*$",  # bare page number line
]


def clean_text(text: str) -> str:
    text = unicodedata.normalize("NFC", text)
    text = re.sub(r"[\u0300-\u036f]", "", text)  # stray combining marks left after NFC
    text = text.replace("\u00ad", "")  # soft hyphen

    lines = text.split("\n")
    lines = [
        l for l in lines
        if not any(re.match(p, l.strip()) for p in HEADER_PATTERNS)
    ]
    text = "\n".join(lines)

    # Join words split by a hyphen at end of line: "cardio-\nvasculaire"
    text = re.sub(r"(\w)-\n([a-zàâçéèêëîïôûùüÿœ])", r"\1\2", text)
    # Collapse spaces, keep line breaks
    text = re.sub(r"[ \t]+", " ", text)
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip()


def clean_documents(docs: list[Document]) -> list[Document]:
    cleaned = []
    for d in docs:
        if d.metadata["page_number"] == 1:  # cover page (rotated text)
            continue
        if "......" in d.page_content:  # table of contents
            continue
        text = clean_text(d.page_content)
        if len(text) < MIN_CHARS:
            continue
        cleaned.append(Document(page_content=text, metadata=d.metadata))
    return cleaned