"""استيراد المعتمرين من Excel/CSV وتحويلهم إلى سجل موحّد.

يقبل أسماء أعمدة عربية أو إنجليزية شائعة، ويعيد قائمة بسجلات موحّدة
بالإضافة إلى قائمة بالأخطاء لكل صف لم يُقرأ.
"""
from __future__ import annotations

import datetime as dt
import re
from dataclasses import dataclass, field
from io import BytesIO

import pandas as pd
from dateutil import parser as dateparser

# خريطة أسماء الأعمدة المحتملة -> الحقل الموحّد
COLUMN_ALIASES: dict[str, tuple[str, ...]] = {
    "full_name": ("name", "full_name", "الاسم", "اسم", "الاسم الكامل"),
    "nationality": ("nationality", "الجنسية", "جنسية"),
    "gender": ("gender", "sex", "الجنس", "النوع"),
    "birth_date": ("birth_date", "dob", "تاريخ الميلاد", "الميلاد", "تاريخ_الميلاد"),
    "passport_no": ("passport", "passport_no", "رقم الجواز", "الجواز", "جواز"),
    "visa_no": ("visa", "visa_no", "رقم التأشيرة", "التأشيرة", "تأشيرة"),
    "whatsapp": ("whatsapp", "phone", "mobile", "الجوال", "واتساب", "رقم الجوال", "الهاتف"),
    "family_key": ("family", "family_key", "العائلة", "رب الأسرة", "مجموعة العائلة"),
    "consent_whatsapp": ("consent", "موافقة", "موافقة واتساب"),
}

MALE_TOKENS = {"m", "male", "ذكر", "رجل", "ذ", "m."}
FEMALE_TOKENS = {"f", "female", "أنثى", "انثى", "امرأة", "أ", "f."}
TRUE_TOKENS = {"1", "true", "yes", "y", "نعم", "موافق", "✓"}


@dataclass
class UnifiedRecord:
    full_name: str
    nationality: str
    gender: str  # M|F
    birth_date: dt.date | None
    passport_no: str
    visa_no: str | None = None
    whatsapp: str | None = None
    family_key: str | None = None
    consent_whatsapp: bool = False


@dataclass
class ImportResult:
    records: list[UnifiedRecord] = field(default_factory=list)
    errors: list[dict] = field(default_factory=list)  # {"row": int, "reason": str}


def _normalize_columns(df: pd.DataFrame) -> dict[str, str]:
    """يربط أعمدة الملف بالحقول الموحّدة. يعيد {unified: actual_column}."""
    mapping: dict[str, str] = {}
    lowered = {str(c).strip().lower(): c for c in df.columns}
    for unified, aliases in COLUMN_ALIASES.items():
        for alias in aliases:
            key = alias.strip().lower()
            if key in lowered:
                mapping[unified] = lowered[key]
                break
    return mapping


def _parse_gender(raw) -> str | None:
    v = str(raw).strip().lower()
    if v in MALE_TOKENS:
        return "M"
    if v in FEMALE_TOKENS:
        return "F"
    return None


def _parse_date(raw) -> dt.date | None:
    if raw is None or (isinstance(raw, float) and pd.isna(raw)):
        return None
    if isinstance(raw, (dt.datetime, pd.Timestamp)):
        return raw.date()
    if isinstance(raw, dt.date):
        return raw
    s = str(raw).strip()
    if not s:
        return None
    # صيغة ISO (yyyy-mm-dd) لا تُقلب؛ غيرها يُفترض يوم/شهر/سنة (الشائع إقليمياً)
    is_iso = bool(re.match(r"^\d{4}-\d{1,2}-\d{1,2}", s))
    try:
        return dateparser.parse(s, dayfirst=not is_iso).date()
    except (ValueError, OverflowError):
        return None


def _read_dataframe(content: bytes, filename: str) -> pd.DataFrame:
    name = filename.lower()
    if name.endswith((".xlsx", ".xlsm", ".xls")):
        return pd.read_excel(BytesIO(content), dtype=str)
    if name.endswith((".csv", ".tsv")):
        sep = "\t" if name.endswith(".tsv") else ","
        return pd.read_csv(BytesIO(content), dtype=str, sep=sep, keep_default_na=False)
    raise ValueError("صيغة ملف غير مدعومة. استخدم Excel أو CSV.")


def import_from_file(content: bytes, filename: str) -> ImportResult:
    df = _read_dataframe(content, filename)
    cols = _normalize_columns(df)
    result = ImportResult()

    required = ("full_name", "nationality", "gender", "passport_no")
    missing = [r for r in required if r not in cols]
    if missing:
        result.errors.append({"row": 0, "reason": f"أعمدة ناقصة: {', '.join(missing)}"})
        return result

    for idx, row in df.iterrows():
        row_no = int(idx) + 2  # +2: صف العناوين + فهرسة من 0
        try:
            name = str(row[cols["full_name"]]).strip()
            nationality = str(row[cols["nationality"]]).strip()
            passport = str(row[cols["passport_no"]]).strip()
            gender = _parse_gender(row[cols["gender"]])

            if not name or not passport or not nationality:
                result.errors.append({"row": row_no, "reason": "اسم/جواز/جنسية ناقص"})
                continue
            if gender is None:
                result.errors.append({"row": row_no, "reason": "الجنس غير واضح (ذكر/أنثى)"})
                continue

            rec = UnifiedRecord(
                full_name=name,
                nationality=nationality,
                gender=gender,
                birth_date=_parse_date(row[cols["birth_date"]]) if "birth_date" in cols else None,
                passport_no=passport,
                visa_no=(str(row[cols["visa_no"]]).strip() or None) if "visa_no" in cols else None,
                whatsapp=(str(row[cols["whatsapp"]]).strip() or None) if "whatsapp" in cols else None,
                family_key=(str(row[cols["family_key"]]).strip() or None) if "family_key" in cols else None,
                consent_whatsapp=(
                    str(row[cols["consent_whatsapp"]]).strip().lower() in TRUE_TOKENS
                    if "consent_whatsapp" in cols
                    else False
                ),
            )
            result.records.append(rec)
        except Exception as exc:  # noqa: BLE001  نريد الاستمرار وتسجيل الصف الفاشل
            result.errors.append({"row": row_no, "reason": f"خطأ غير متوقع: {exc}"})

    return result
