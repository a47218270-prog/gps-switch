"""تشفير الحقول الحساسة (رقم الجواز) باستخدام Fernet.

رقم الجواز يُخزَّن مشفّراً، ولا يظهر كاملاً في الواجهة أو السجلات — آخر 4 أرقام فقط.
"""
import hashlib

from cryptography.fernet import Fernet, InvalidToken

from .config import get_settings

_settings = get_settings()


def _fernet() -> Fernet:
    key = _settings.field_encryption_key
    if not key:
        raise RuntimeError(
            "FIELD_ENCRYPTION_KEY غير مضبوط. ولّده بـ: "
            "python -c \"from cryptography.fernet import Fernet; print(Fernet.generate_key().decode())\""
        )
    return Fernet(key.encode())


def encrypt(value: str) -> str:
    """يشفّر نصاً ويعيده كسلسلة قابلة للتخزين."""
    return _fernet().encrypt(value.encode()).decode()


def decrypt(token: str) -> str:
    try:
        return _fernet().decrypt(token.encode()).decode()
    except InvalidToken as exc:  # pragma: no cover
        raise RuntimeError("تعذّر فك التشفير — مفتاح غير صحيح؟") from exc


def last4(value: str) -> str:
    """آخر 4 أرقام فقط للعرض الآمن."""
    v = (value or "").strip()
    return ("****" + v[-4:]) if len(v) >= 4 else "****"


def dedup_fingerprint(passport_no: str, nationality: str) -> str:
    """بصمة فريدة = SHA-256(رقم الجواز + الجنسية) بعد التطبيع.

    تُستخدم لمنع التكرار دون تخزين رقم الجواز بوضوح في المفتاح.
    """
    p = (passport_no or "").strip().upper()
    n = (nationality or "").strip().upper()
    return hashlib.sha256(f"{p}|{n}".encode()).hexdigest()
