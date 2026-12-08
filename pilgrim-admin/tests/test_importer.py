import datetime as dt

from app.ingest.importer import import_from_file


def test_import_arabic_columns(make_xlsx):
    data = make_xlsx(
        [
            {
                "الاسم": "محمد",
                "الجنسية": "مصري",
                "الجنس": "ذكر",
                "تاريخ الميلاد": "1990-01-02",
                "رقم الجواز": "A1",
                "واتساب": "+201",
                "موافقة": "نعم",
            },
        ]
    )
    res = import_from_file(data, "f.xlsx")
    assert not res.errors
    assert len(res.records) == 1
    r = res.records[0]
    assert r.full_name == "محمد"
    assert r.gender == "M"
    assert r.birth_date == dt.date(1990, 1, 2)
    assert r.whatsapp == "+201"
    assert r.consent_whatsapp is True


def test_import_english_columns(make_xlsx):
    data = make_xlsx(
        [
            {"name": "Ali", "nationality": "EGY", "sex": "female", "passport": "B2"},
        ]
    )
    res = import_from_file(data, "f.xlsx")
    assert not res.errors
    assert res.records[0].gender == "F"


def test_missing_required_column_reports_error(make_xlsx):
    data = make_xlsx([{"الاسم": "محمد", "الجنسية": "مصري", "الجنس": "ذكر"}])  # لا جواز
    res = import_from_file(data, "f.xlsx")
    assert res.records == []
    assert res.errors
    assert "passport_no" in res.errors[0]["reason"]


def test_row_with_unknown_gender_is_error(make_xlsx):
    data = make_xlsx(
        [
            {"الاسم": "محمد", "الجنسية": "مصري", "الجنس": "غير", "رقم الجواز": "A1"},
            {"الاسم": "علي", "الجنسية": "مصري", "الجنس": "ذكر", "رقم الجواز": "A2"},
        ]
    )
    res = import_from_file(data, "f.xlsx")
    assert len(res.records) == 1  # الصف الصالح فقط
    assert len(res.errors) == 1
    assert res.errors[0]["row"] == 2  # رقم صف مع العناوين


def test_unsupported_format_raises(make_xlsx):
    import pytest

    with pytest.raises(ValueError):
        import_from_file(b"x", "f.txt")
