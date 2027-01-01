import sys
import time

q = " ".join(sys.argv[1:]) or "What should I do if I miss a dose of my diabetes medication?"

t = time.perf_counter()
from rag.chain import RagAnswer, format_context, prompt
from rag.llm import get_llm
from rag.retriever import retrieve
print(f"imports          {time.perf_counter() - t:5.1f}s")

t = time.perf_counter()
from rag.embeddings import get_embeddings
get_embeddings()
print(f"modèle e5        {time.perf_counter() - t:5.1f}s  (une seule fois par processus)")

t = time.perf_counter()
docs = [d for d, _ in retrieve(q, k=6)]
print(f"retrieve (1er)   {time.perf_counter() - t:5.1f}s")

t = time.perf_counter()
docs = [d for d, _ in retrieve(q, k=6)]
print(f"retrieve (2e)    {time.perf_counter() - t:5.1f}s")

t = time.perf_counter()
messages = prompt.invoke({"context": format_context(docs), "question": q})
get_llm().with_structured_output(RagAnswer).invoke(messages)
print(f"réponse LLM      {time.perf_counter() - t:5.1f}s")