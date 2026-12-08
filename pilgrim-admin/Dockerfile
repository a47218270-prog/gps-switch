# صورة التطبيق (FastAPI) — تشغيل عبر uvicorn
FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

WORKDIR /app

# تثبيت التبعيات أولاً للاستفادة من طبقات الكاش
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# نسخ الكود
COPY app ./app

# مجلد التخزين (يُركَّب كـ volume في docker-compose)
RUN mkdir -p /app/data/storage

EXPOSE 8000

# فحص صحة بسيط
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
    CMD python -c "import urllib.request,sys; sys.exit(0 if urllib.request.urlopen('http://127.0.0.1:8000/health').status==200 else 1)"

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
