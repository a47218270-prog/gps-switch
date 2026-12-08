"""عامل مستقل يعالج طابور الإشعارات دورياً.

التشغيل:  python -m app.worker
يسحب الإشعارات المعلّقة كل queue_poll_seconds ويرسلها عبر واتساب.
يُشغَّل كخدمة منفصلة (أو حاوية) بجانب تطبيق الويب.
"""

from __future__ import annotations

import logging
import signal
import time

from .config import get_settings
from .db import SessionLocal, init_db
from .services import whatsapp

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
log = logging.getLogger("worker")

settings = get_settings()
_running = True


def _stop(signum, _frame):
    global _running
    log.info("إشارة إيقاف (%s) — سيتوقف العامل بعد الدورة الحالية", signum)
    _running = False


def run() -> None:
    init_db()
    signal.signal(signal.SIGTERM, _stop)
    signal.signal(signal.SIGINT, _stop)
    log.info(
        "بدء العامل: كل %ss، دفعة %s، واتساب %s",
        settings.queue_poll_seconds,
        settings.queue_batch_size,
        "مُفعّل" if settings.whatsapp_enabled else "معطّل",
    )
    while _running:
        db = SessionLocal()
        try:
            result = whatsapp.process_queue(db, limit=settings.queue_batch_size)
            if result["sent"] or result["failed"]:
                log.info("دورة: أُرسل %s، فشل %s", result["sent"], result["failed"])
        except Exception:  # noqa: BLE001
            log.exception("خطأ في دورة المعالجة")
        finally:
            db.close()
        # نوم قابل للمقاطعة
        for _ in range(settings.queue_poll_seconds):
            if not _running:
                break
            time.sleep(1)
    log.info("توقف العامل.")


if __name__ == "__main__":
    run()
