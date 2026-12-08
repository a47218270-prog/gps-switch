"""تطبيق الويب (FastAPI): صفحة دخول محمية، رفع ومراجعة، لوحة متابعة، وتصدير.

يُفتح داخل شبكة المكتب أو خلف Cloudflare Access، ولا يُنشر مباشرة على الإنترنت.
"""

from __future__ import annotations

import datetime as dt
from contextlib import asynccontextmanager
from urllib.parse import quote

from fastapi import Depends, FastAPI, Form, Request, Response, UploadFile
from fastapi.responses import HTMLResponse, JSONResponse, PlainTextResponse, RedirectResponse
from fastapi.staticfiles import StaticFiles
from fastapi.templating import Jinja2Templates
from starlette.middleware.sessions import SessionMiddleware

from .config import get_settings
from .db import get_db, init_db
from .ingest.importer import import_from_file
from .models import Batch, Group, Permit, Pilgrim
from .security import authenticate, current_user, ensure_admin
from .services import excel_export, grouping, processing, whatsapp
from .services import permits as permits_svc

settings = get_settings()


@asynccontextmanager
async def lifespan(_app: FastAPI):
    """عند الإقلاع: إنشاء الجداول وحساب المشرف."""
    init_db()
    from .db import SessionLocal

    db = SessionLocal()
    try:
        ensure_admin(db)
    finally:
        db.close()
    yield


app = FastAPI(title="نظام إدارة دفعات المعتمرين", lifespan=lifespan)
app.add_middleware(
    SessionMiddleware,
    secret_key=settings.session_secret,
    max_age=settings.session_max_age_minutes * 60,
    same_site="lax",
    https_only=False,  # خلف Cloudflare Tunnel يمكن ضبطه True
)

templates = Jinja2Templates(directory="app/templates")
app.mount("/static", StaticFiles(directory="app/static"), name="static")

# مراجعات مؤقتة في الذاكرة بانتظار تأكيد المشرف (مفتاحها معرّف الدفعة)
_pending_reviews: dict[int, list[processing.ReviewRow]] = {}


def _guard(request: Request) -> str | None:
    return current_user(request)


# ----------------------------- المصادقة -----------------------------
@app.get("/login", response_class=HTMLResponse)
def login_page(request: Request):
    return templates.TemplateResponse("login.html", {"request": request, "error": None})


@app.post("/login")
def login_submit(request: Request, username: str = Form(...), password: str = Form(...), db=Depends(get_db)):
    ok, err = authenticate(db, username, password)
    if not ok:
        return templates.TemplateResponse("login.html", {"request": request, "error": err}, status_code=401)
    request.session["user"] = username
    return RedirectResponse(url="/", status_code=302)


@app.get("/logout")
def logout(request: Request):
    request.session.clear()
    return RedirectResponse(url="/login", status_code=302)


# ----------------------------- لوحة المتابعة -----------------------------
@app.get("/", response_class=HTMLResponse)
def dashboard(request: Request, qsent: int | None = None, qfailed: int | None = None, db=Depends(get_db)):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)

    flash = None
    if qsent is not None or qfailed is not None:
        flash = f"معالجة الطابور: أُرسل {qsent or 0}، فشل {qfailed or 0}"

    batches = db.query(Batch).order_by(Batch.created_at.desc()).all()
    rows = []
    for b in batches:
        accepted = db.query(Pilgrim).filter(Pilgrim.batch_id == b.id, Pilgrim.excluded.is_(False)).count()
        excluded = db.query(Pilgrim).filter(Pilgrim.batch_id == b.id, Pilgrim.excluded.is_(True)).count()
        groups = db.query(Group).filter(Group.batch_id == b.id).count()
        permits_sent = db.query(Permit).filter(Permit.batch_id == b.id, Permit.status == "sent").count()
        rows.append(
            {
                "batch": b,
                "accepted": accepted,
                "excluded": excluded,
                "groups": groups,
                "permits_sent": permits_sent,
            }
        )

    queue = whatsapp.queue_stats(db)
    return templates.TemplateResponse(
        "dashboard.html",
        {
            "request": request,
            "rows": rows,
            "queue": queue,
            "whatsapp_enabled": settings.whatsapp_enabled,
            "flash": flash,
        },
    )


# ----------------------------- طابور الإشعارات -----------------------------
@app.post("/notifications/process")
def notifications_process(request: Request, db=Depends(get_db)):
    """يشغّل دورة واحدة لمعالجة طابور الإشعارات (إرسال المعلّق)."""
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    result = whatsapp.process_queue(db, limit=settings.queue_batch_size)
    return RedirectResponse(url=f"/?qsent={result['sent']}&qfailed={result['failed']}", status_code=302)


# ----------------------------- إنشاء دفعة + رفع -----------------------------
@app.get("/upload", response_class=HTMLResponse)
def upload_page(request: Request):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    return templates.TemplateResponse("upload.html", {"request": request})


@app.post("/upload")
async def upload_submit(
    request: Request,
    name: str = Form(...),
    date_from: str = Form(...),
    date_to: str = Form(...),
    file: UploadFile = Form(...),
    db=Depends(get_db),
):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)

    batch = Batch(
        name=name,
        date_from=dt.date.fromisoformat(date_from),
        date_to=dt.date.fromisoformat(date_to),
        status="open",
    )
    db.add(batch)
    db.commit()
    db.refresh(batch)

    content = await file.read()
    result = import_from_file(content, file.filename or "upload.xlsx")
    rows = processing.review_records(db, batch, result.records)
    _pending_reviews[batch.id] = rows

    return RedirectResponse(url=f"/review/{batch.id}", status_code=302)


@app.get("/review/{batch_id}", response_class=HTMLResponse)
def review_page(request: Request, batch_id: int, db=Depends(get_db)):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    batch = db.get(Batch, batch_id)
    rows = _pending_reviews.get(batch_id, [])
    accepted = [r for r in rows if r.accepted]
    excluded = [r for r in rows if not r.accepted]
    return templates.TemplateResponse(
        "review.html",
        {"request": request, "batch": batch, "accepted": accepted, "excluded": excluded},
    )


@app.post("/review/{batch_id}/confirm")
def review_confirm(request: Request, batch_id: int, db=Depends(get_db)):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    batch = db.get(Batch, batch_id)
    rows = _pending_reviews.pop(batch_id, [])
    processing.persist_review(db, batch, rows)
    grouping.build_groups(db, batch)
    return RedirectResponse(url="/", status_code=302)


# ----------------------------- تصدير Excel -----------------------------
@app.get("/batch/{batch_id}/excel")
def export_excel(request: Request, batch_id: int, passport: int = 0, db=Depends(get_db)):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    batch = db.get(Batch, batch_id)
    data = excel_export.build_batch_workbook(db, batch, include_passport_last4=bool(passport))
    # ترويسة HTTP تقبل latin-1 فقط؛ لذا اسم ASCII بسيط + النسخة العربية بترميز RFC 5987
    ascii_name = f"batch-{batch.id}.xlsx"
    utf8_name = quote(f"دفعة-{batch.id}-{batch.name}.xlsx")
    disposition = f"attachment; filename=\"{ascii_name}\"; filename*=UTF-8''{utf8_name}"
    return Response(
        content=data,
        media_type="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        headers={"Content-Disposition": disposition},
    )


# ----------------------------- تفاصيل الدفعة: مجموعات وتصاريح -----------------------------
def _latest_permit(db, pilgrim_id: int) -> Permit | None:
    return db.query(Permit).filter(Permit.pilgrim_id == pilgrim_id).order_by(Permit.created_at.desc()).first()


@app.get("/batch/{batch_id}", response_class=HTMLResponse)
def batch_detail(
    request: Request, batch_id: int, sent: int | None = None, status: str | None = None, db=Depends(get_db)
):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    batch = db.get(Batch, batch_id)
    if not batch:
        return RedirectResponse(url="/", status_code=302)

    flash = None
    if sent and status:
        label = {
            "sent": "تم إرسال التصريح ✅",
            "skipped": "التصريح مُرسَل مسبقاً",
            "failed": "تعذّر الإرسال ❌",
        }.get(status, status)
        flash = {"ok": status in ("sent", "skipped"), "text": label}

    groups = db.query(Group).filter(Group.batch_id == batch_id).order_by(Group.gender, Group.number).all()

    def member_view(p: Pilgrim) -> dict:
        permit = _latest_permit(db, p.id)
        return {
            "pilgrim": p,
            "permit": permit,
            "permit_status": permit.status if permit else "not_shown",
            "can_notify": bool(p.consent_whatsapp and p.whatsapp),
        }

    group_views = []
    for g in groups:
        members = db.query(Pilgrim).filter(Pilgrim.group_id == g.id).order_by(Pilgrim.full_name).all()
        group_views.append({"group": g, "members": [member_view(m) for m in members]})

    # معتمَرون مقبولون بلا مجموعة (حالة نادرة)
    ungrouped = (
        db.query(Pilgrim)
        .filter(Pilgrim.batch_id == batch_id, Pilgrim.excluded.is_(False), Pilgrim.group_id.is_(None))
        .all()
    )

    # عدّادات التصاريح
    counts = {"not_shown": 0, "ready": 0, "sent": 0}
    for gv in group_views:
        for m in gv["members"]:
            counts[m["permit_status"]] = counts.get(m["permit_status"], 0) + 1

    return templates.TemplateResponse(
        "batch_detail.html",
        {
            "request": request,
            "batch": batch,
            "group_views": group_views,
            "ungrouped": [member_view(p) for p in ungrouped],
            "counts": counts,
            "whatsapp_enabled": settings.whatsapp_enabled,
            "flash": flash,
        },
    )


# ----------------------------- رفع تصريح مستلَم -----------------------------
@app.post("/pilgrim/{pilgrim_id}/permit")
async def upload_permit(
    request: Request,
    pilgrim_id: int,
    file: UploadFile = Form(...),
    appointment: str = Form(""),
    db=Depends(get_db),
):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    pilgrim = db.get(Pilgrim, pilgrim_id)
    content = await file.read()
    appt = None
    if appointment:
        appt = dt.datetime.fromisoformat(appointment)
    permits_svc.archive_permit(db, pilgrim, content, appointment_at=appt)
    return RedirectResponse(url=f"/batch/{pilgrim.batch_id}", status_code=302)


@app.get("/permit/{permit_id}/download")
def download_permit(request: Request, permit_id: int, db=Depends(get_db)):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    permit = db.get(Permit, permit_id)
    if not permit:
        return RedirectResponse(url="/", status_code=302)
    content = permits_svc.read_permit_bytes(permit)
    pilgrim = db.get(Pilgrim, permit.pilgrim_id)
    group_no = pilgrim.group.number if pilgrim and pilgrim.group else "0"
    batch = db.get(Batch, permit.batch_id)
    # اسم الملف وفق النمط المطلوب، بدون رقم جواز
    utf8_name = quote(f"{batch.name}_{batch.date_from}_مجموعة-{group_no}_{pilgrim.full_name}.pdf")
    disposition = f"attachment; filename=\"permit-{permit.id}.pdf\"; filename*=UTF-8''{utf8_name}"
    return Response(
        content=content, media_type="application/pdf", headers={"Content-Disposition": disposition}
    )


@app.post("/pilgrim/{pilgrim_id}/notify")
def notify_pilgrim(
    request: Request, pilgrim_id: int, template: str = Form("rawdah_appointment"), db=Depends(get_db)
):
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    pilgrim = db.get(Pilgrim, pilgrim_id)
    whatsapp.queue_notification(db, pilgrim, template)
    return RedirectResponse(url=f"/batch/{pilgrim.batch_id}", status_code=302)


@app.post("/permit/{permit_id}/send")
def send_permit(request: Request, permit_id: int, db=Depends(get_db)):
    """يرسل ملف التصريح للمعتمر نفسه عبر واتساب (قالب مستند معتمد)."""
    if not _guard(request):
        return RedirectResponse(url="/login", status_code=302)
    permit = db.get(Permit, permit_id)
    if not permit:
        return RedirectResponse(url="/", status_code=302)
    result = whatsapp.send_permit_document(db, permit)
    # نمرّر نتيجة مختصرة عبر معامل URL لعرضها
    return RedirectResponse(
        url=f"/batch/{permit.batch_id}?sent={permit.pilgrim_id}&status={result['status']}",
        status_code=302,
    )


# ----------------------------- webhook حالة التسليم من واتساب -----------------------------
@app.get("/webhooks/whatsapp")
def whatsapp_webhook_verify(request: Request):
    """تحقّق اشتراك Meta: يعيد hub.challenge إذا طابق رمز التحقّق."""
    params = request.query_params
    challenge = whatsapp.verify_webhook(
        params.get("hub.mode"), params.get("hub.verify_token"), params.get("hub.challenge")
    )
    if challenge is None:
        return PlainTextResponse("forbidden", status_code=403)
    return PlainTextResponse(challenge)


@app.post("/webhooks/whatsapp")
async def whatsapp_webhook_receive(request: Request, db=Depends(get_db)):
    """يستقبل تحديثات حالة التسليم. يتحقّق من التوقيع ثم يحدّث الإشعارات."""
    body = await request.body()
    signature = request.headers.get("X-Hub-Signature-256")
    if not whatsapp.verify_signature(body, signature):
        return JSONResponse({"error": "invalid signature"}, status_code=403)
    import json

    try:
        payload = json.loads(body)
    except ValueError:
        return JSONResponse({"error": "bad json"}, status_code=400)
    result = whatsapp.handle_status_webhook(db, payload)
    # واتساب يتوقّع 200 دائماً عند النجاح
    return JSONResponse({"ok": True, **result})


# ----------------------------- فحص صحة -----------------------------
@app.get("/health")
def health():
    return {
        "status": "ok",
        "whatsapp_enabled": settings.whatsapp_enabled,
        "webhook_configured": bool(settings.whatsapp_app_secret and settings.whatsapp_verify_token),
    }
