# Production API image. Secrets come from the host's environment, never from the image.
FROM python:3.12-slim
RUN apt-get update && apt-get install -y --no-install-recommends libgomp1 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 HF_HOME=/models DAILYLEARN_DOCUMENT_DATA_DIR=/data
COPY backend/requirements.txt backend/document-requirements.txt backend/gemini-requirements.txt backend/
RUN pip install --no-cache-dir -r backend/document-requirements.txt -r backend/gemini-requirements.txt
COPY backend/ backend/
COPY contracts/ contracts/
# Bake in the embedding models so a cold start does not download them.
RUN python -c "from backend.embeddings import MultilingualEncoder; MultilingualEncoder()" \
 && python -c "from backend.document_index import create_document_encoder; create_document_encoder()"
RUN useradd --system app && mkdir -p /data && cp backend/.env.example backend/.env && chown -R app /data backend/.env
USER app
ENV HF_HUB_OFFLINE=1
CMD ["python", "-m", "backend.serve_production"]
