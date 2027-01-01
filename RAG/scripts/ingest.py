from rag.cleaner import clean_documents
from rag.loader import load_pdf
from rag.splitter import split_documents
from rag.vectorstore import collection_name, get_vectorstore

chunks = split_documents(clean_documents(load_pdf()))
store = get_vectorstore(reset=True)  # re-ingestion starts from a clean collection
ids = [f"chunk-{c.metadata['chunk_id']}" for c in chunks]
store.add_documents(chunks, ids=ids)
print(f"Ingested {len(chunks)} chunks into '{collection_name()}'")