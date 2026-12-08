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


def _base_url() -> str:
    return f"https://graph.facebook.com/{settings.whatsapp_api_version}/{settings.whatsapp_phone_number_id}"


def _auth_headers() -> dict:
    return {"Authorization": f"Bearer {settings.whatsapp_access_token}"}


def _send_template(to: str, template_name: str, lang: str, components: list | None = None) -> dict:
    """يرسل قالباً معتمداً عبر Cloud API. يرمي استثناءً عند الفشل."""
    payload = {
        "messaging_product": "whatsapp",
        "to": to,
        "type": "template",
        "template": {"name": template_name, "language": {"code": lang}},
    }
    if components:
        payload["template"]["components"] = components

    with httpx.Client(timeout=30) as client:
        resp = client.post(f"{_base_url()}/messages", json=payload, headers=_auth_headers())
        resp.raise_for_status()
        return resp.json()


def _upload_media(content: bytes, filename: str, mime: str = "application/pdf") -> str:
    """يرفع ملفاً إلى وسائط واتساب ويعيد media_id. الملف يبقى خاصاً (لا رابط عام)."""
    files = {
        "file": (filename, content, mime),
        "messaging_product": (None, "whatsapp"),
        "type": (None, mime),
    }
    with httpx.Client(timeout=60) as client:
        resp = client.post(f"{_base_url()}/media", files=files, headers=_auth_headers())
        resp.raise_for_status()
        return resp.json()["id"]


def send_permit_document(db: Session, permit, template: str = "permit_document",
                         lang: str = "ar") -> dict:
    """يرسل ملف التصريح (PDF المؤرشف) للمعتمر نفسه فقط عبر قالب مستند معتمد.

    الضوابط:
      • يُرسل إلى رقم المعتمر صاحب التصريح فقط — لا يُرسَل تصريح شخص لآخر.
      • يتطلب موافقة المعتمر ووجود رقمه.
      • يقرأ الملف ويتحقّق من بصمة SHA-256 قبل الرفع.
      • مفتاح منع التكرار يمنع إرسال نفس التصريح مرتين.

    يعيد {"status": sent|skipped|failed, "detail": str}.
    """
    from .permits import read_permit_bytes  # تجنّب الاستيراد الدائري

    pilgrim = db.get(Pilgrim, permit.pilgrim_id)
    if not pilgrim:
        return {"status": "failed", "detail": "المعتمر غير موجود"}
    if not pilgrim.consent_whatsapp or not pilgrim.whatsapp:
        return {"status": "failed", "detail": "لا توجد موافقة أو رقم واتساب للمعتمر"}
    if permit.status == "not_shown" or not permit.file_path:
        return {"status": "failed", "detail": "لا يوجد ملف تصريح مؤرشف"}

    key = _dedup_key(pilgrim.id, template, str(permit.id))
    existing = db.query(Notification).filter(Notification.dedup_key == key).first()
    if existing and existing.status == "sent":
        return {"status": "skipped", "detail": "سبق إرسال هذا التصريح"}

    note = existing or Notification(pilgrim_id=pilgrim.id, template=template,
                                    dedup_key=key, status="queued")
    if not existing:
        db.add(note)

    if not settings.whatsapp_enabled:
        note.status = "failed"
        note.last_error = "إعداد واتساب غير مكتمل (تشغيل معطّل)"
        db.commit()
        return {"status": "failed", "detail": note.last_error}

    try:
        content = read_permit_bytes(permit)  # يتحقّق من البصمة داخلياً
        group_no = pilgrim.group.number if pilgrim.group else 0
        doc_name = f"تصريح-مجموعة{group_no}-{pilgrim.full_name}.pdf"
        media_id = _upload_media(content, doc_name)

        components = [
            {
                "type": "header",
                "parameters": [
                    {"type": "document", "document": {"id": media_id, "filename": doc_name}}
                ],
            },
            {
                "type": "body",
                "parameters": [{"type": "text", "text": pilgrim.full_name}],
            },
        ]
        result = _send_template(pilgrim.whatsapp, template, lang, components)

        note.status = "sent"
        note.provider_msg_id = result.get("messages", [{}])[0].get("id")
        permit.status = "sent"
        db.commit()
        return {"status": "sent", "detail": note.provider_msg_id or "تم الإرسال"}
    except Exception as exc:  # noqa: BLE001
        note.status = "failed"
        note.last_error = str(exc)[:300]
        db.commit()
        return {"status": "failed", "detail": note.last_error}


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
