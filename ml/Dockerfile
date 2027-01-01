FROM python:3.12-slim

ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 MODEL_PATH=/models/diabetes_risk_model.joblib
WORKDIR /srv/ml

COPY requirements-api.txt .
RUN python -m pip install --no-cache-dir -r requirements-api.txt \
    && useradd --uid 10001 --no-create-home --shell /usr/sbin/nologin ml

COPY app/ ./app/
USER ml
EXPOSE 8000

# The model is not in the image: mount the models/ folder on /models
HEALTHCHECK --interval=5s --timeout=3s --start-period=45s --retries=6 \
    CMD ["python", "-c", "from urllib.request import urlopen; urlopen('http://127.0.0.1:8000/health', timeout=2).close()"]

CMD ["python", "-m", "uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
