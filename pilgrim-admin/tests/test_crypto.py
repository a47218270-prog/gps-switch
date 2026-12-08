from app.crypto import dedup_fingerprint, decrypt, encrypt, last4


def test_encrypt_decrypt_roundtrip():
    token = encrypt("A12345678")
    assert token != "A12345678"
    assert decrypt(token) == "A12345678"


def test_last4_masks():
    assert last4("A12345678") == "****5678"
    assert last4("12") == "****"
    assert last4("") == "****"


def test_dedup_fingerprint_is_deterministic_and_normalized():
    a = dedup_fingerprint("a123", "مصري")
    b = dedup_fingerprint("A123", " مصري ")
    assert a == b  # تطبيع الحالة والمسافات
    assert len(a) == 64


def test_dedup_fingerprint_differs_by_nationality():
    assert dedup_fingerprint("A123", "مصري") != dedup_fingerprint("A123", "سعودي")
