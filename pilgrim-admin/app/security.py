"""المصادقة: كلمات مرور argon2، قفل بعد محاولات فاشلة، وحماية المسارات بالجلسة."""
from __future__ import annotations

import datetime as dt

from argon2 import PasswordHasher
from argon2.exceptions import VerifyMismatchError
from fastapi import Request
from fastapi.responses import RedirectResponse
from sqlalchemy.orm import Session

from .config import get_settings
from .models import AdminUser

settings = get_settings()
_ph = PasswordHasher()


def hash_password(raw: str) -> str:
    return _ph.hash(raw)


def verify_password(hashed: str, raw: str) -> bool:
    try:
        return _ph.verify(hashed, raw)
    except VerifyMismatchError:
        return False


def ensure_admin(db: Session) -> None:
    """ينشئ حساب المشرف من متغيرات البيئة إن لم يوجد."""
    user = db.query(AdminUser).filter(AdminUser.username == settings.admin_username).first()
    if not user:
        db.add(AdminUser(username=settings.admin_username,
                         password_hash=hash_password(settings.admin_password)))
        db.commit()


def _now() -> dt.datetime:
    return dt.datetime.now(dt.timezone.utc)


def authenticate(db: Session, username: str, password: str) -> tuple[bool, str | None]:
    """يعيد (نجاح، رسالة خطأ). يطبّق القفل بعد تجاوز الحد."""
    user = db.query(AdminUser).filter(AdminUser.username == username).first()
    if not user:
        return False, "بيانات الدخول غير صحيحة"

    locked_until = user.locked_until
    if locked_until and locked_until.tzinfo is None:
        # SQLite يعيد قيمة بلا منطقة زمنية؛ نعاملها كـ UTC
        locked_until = locked_until.replace(tzinfo=dt.timezone.utc)
    if locked_until and locked_until > _now():
        return False, "الحساب مقفل مؤقتاً، حاول لاحقاً"

    if verify_password(user.password_hash, password):
        user.failed_attempts = 0
        user.locked_until = None
        db.commit()
        return True, None

    user.failed_attempts += 1
    if user.failed_attempts >= settings.login_max_attempts:
        user.locked_until = _now() + dt.timedelta(minutes=settings.login_lockout_minutes)
        user.failed_attempts = 0
    db.commit()
    return False, "بيانات الدخول غير صحيحة"


def current_user(request: Request) -> str | None:
    return request.session.get("user")


def require_login(request: Request):
    """يُستخدم كاعتمادية (dependency). يعيد اسم المستخدم أو يحوّل لصفحة الدخول."""
    user = current_user(request)
    if not user:
        return RedirectResponse(url="/login", status_code=302)
    return user
