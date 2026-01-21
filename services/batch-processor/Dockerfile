FROM apache/spark:3.5.0-python3

USER root

WORKDIR /app

# Copy requirements and install Python dependencies
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt && \
    pip install psycopg2-binary

# Copy batch processing scripts
COPY batch_processor.py .
COPY scheduled_jobs.py .

# Create entrypoint script
RUN echo '#!/bin/bash\ncd /app\nif [ "$1" = "daily" ]; then python -u batch_processor.py; else exec "$@"; fi' > /app/entrypoint.sh && chmod +x /app/entrypoint.sh

HEALTHCHECK --interval=30s --timeout=10s --start-period=5s --retries=3 \
    CMD python -c "import pyspark; print('OK')" || exit 1

ENTRYPOINT ["/app/entrypoint.sh"]
CMD ["daily"]
