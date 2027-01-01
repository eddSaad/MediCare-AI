FROM python:3.13-slim

ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 HF_HOME=/opt/huggingface
WORKDIR /srv/rag

COPY requirements.txt .
# CPU build of PyTorch first: the default one brings several GB of CUDA libraries
RUN python -m pip install --no-cache-dir --index-url https://download.pytorch.org/whl/cpu \
        "$(grep '^torch==' requirements.txt)" \
    && python -m pip install --no-cache-dir -r requirements.txt \
    && useradd --uid 10001 --no-create-home --shell /usr/sbin/nologin rag

# The embedding model is part of the image, so the service never downloads it at startup
RUN python -c "from huggingface_hub import snapshot_download; \
snapshot_download('intfloat/multilingual-e5-small', \
allow_patterns=['*.json', '*.txt', '*.model', 'model.safetensors', '1_Pooling/*'], \
ignore_patterns=['onnx/*', 'openvino/*'])"
ENV HF_HUB_OFFLINE=1

COPY rag/ ./rag/
COPY scripts/ ./scripts/
USER rag
EXPOSE 8002

HEALTHCHECK --interval=10s --timeout=3s --start-period=90s --retries=6 \
    CMD ["python", "-c", "from urllib.request import urlopen; urlopen('http://127.0.0.1:8002/health', timeout=2).close()"]

CMD ["python", "-m", "uvicorn", "rag.api:app", "--host", "0.0.0.0", "--port", "8002"]
