"""إرسال إشعارات عبر WhatsApp Cloud API الرسمي من Meta فقط.

شروط الاستخدام الصحيح:
  • رقم أعمال موثّق وقوالب (templates) معتمدة مسبقاً من Meta.
  • الرسائل المبدوءة من الشركة تُرسل كقالب معتمد، لا كنص حر.
  • لا يُرسل إلا لمن سجّل موافقته (consent_whatsapp=True).
  • مفتاح منع التكرار يضمن عدم إرسال نفس الرسالة مرتين.
"""
from __future__ import annotations

import hashlib

import httpx
from sqlalchemy.orm import Session

from ..config import get_settings
from ..models import Notification, Pilgrim

settings = get_settings()


def _dedup_key(pilgrim_id: int, template: str, extra: str = "") -> str:
    return hashlib.sha256(f"{pilgrim_id}|{template}|{extra}".encode()).hexdigest()[:32]


def queue_notification(db: Session, pilgrim: Pilgrim, template: str, extra: str = "") -> Notification | None:
    """يضيف إشعاراً للطابور إن لم يكن مكرراً وكان المعتمر موافقاً. يعيد السجل أو None."""
    if not pilgrim.consent_whatsapp or not pilgrim.whatsapp:
        return None
    key = _dedup_key(pilgrim.id, template, extra)
    existing = db.query(Notification).filter(Notification.dedup_key == key).first()
    if existing:
        return existing
    note = Notification(pilgrim_id=pilgrim.id, template=template, dedup_key=key, status="queued")
    db.add(note)
    db.commit()
    db.refresh(note)
    return note


def _send_template(to: str, template_name: str, lang: str, components: list | None = None) -> dict:
    """يرسل قالباً معتمداً عبر Cloud API. يرمي استثناءً عند الفشل."""
    url = (
        f"https://graph.facebook.com/{settings.whatsapp_api_version}"
        f"/{settings.whatsapp_phone_number_id}/messages"
    )
    payload = {
        "messaging_product": "whatsapp",
        "to": to,
        "type": "template",
        "template": {"name": template_name, "language": {"code": lang}},
    }
    if components:
        payload["template"]["components"] = components

    headers = {"Authorization": f"Bearer {settings.whatsapp_access_token}"}
    with httpx.Client(timeout=30) as client:
        resp = client.post(url, json=payload, headers=headers)
        resp.raise_for_status()
        return resp.json()


def process_queue(db: Session, limit: int = 50) -> dict:
    """يرسل الإشعارات المعلّقة. يحتاج إعداد واتساب؛ وإلا يعلّمها failed بسبب التعطيل."""
    pending = (
        db.query(Notification)
        .filter(Notification.status == "queued")
        .order_by(Notification.created_at)
        .limit(limit)
        .all()
    )
    sent = failed = 0
    for note in pending:
        pilgrim = db.get(Pilgrim, note.pilgrim_id)
        if not pilgrim or not pilgrim.whatsapp or not pilgrim.consent_whatsapp:
            note.status = "failed"
            note.last_error = "لا يوجد رقم أو موافقة"
            failed += 1
            continue
        if not settings.whatsapp_enabled:
            note.status = "failed"
            note.last_error = "إعداد واتساب غير مكتمل (تشغيل معطّل)"
            failed += 1
            continue
        try:
            result = _send_template(pilgrim.whatsapp, note.template, "ar")
            note.status = "sent"
            note.provider_msg_id = result.get("messages", [{}])[0].get("id")
            sent += 1
        except Exception as exc:  # noqa: BLE001
            note.status = "failed"
            note.last_error = str(exc)[:300]
            failed += 1
    db.commit()
    return {"sent": sent, "failed": failed}
