import psycopg
from rag.config import settings

url = settings.connection_string.replace("+psycopg", "")

with psycopg.connect(url, autocommit=True) as conn:
    conn.execute("CREATE EXTENSION IF NOT EXISTS vector")
    version = conn.execute(
        "SELECT extversion FROM pg_extension WHERE extname = 'vector'"
    ).fetchone()
    print("pgvector version:", version[0])