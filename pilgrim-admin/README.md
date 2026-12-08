# نظام إدارة دفعات المعتمرين (الطبقة الإدارية)

نظام إدارة بيانات ومخرجات لشركة عمرة: استيراد المعتمرين، منع التكرار، فلترة الأعمار،
تكوين المجموعات، تصدير Excel، أرشفة التصاريح المستلَمة رسمياً، وإشعارات واتساب رسمية.

> **ما لا يفعله النظام:** لا يفتح تطبيق نسك، ولا يحجز، ولا يتصل بأي جهاز/محاكي،
> ولا يولّد أو يعدّل أي تصريح أو رمز QR. هو نظام إدارة بيانات ومخرجات فقط.
> عملية الحجز نفسها تتم بالطريقة التي تقرّها المنصة.

## المكوّنات

| الطبقة | الملف | الدور |
|--------|-------|-------|
| الإعداد | `app/config.py` | قراءة الإعدادات من `.env` |
| قاعدة البيانات | `app/db.py`, `app/models.py` | Postgres (أو SQLite للتطوير) |
| التشفير | `app/crypto.py` | تشفير رقم الجواز + بصمة منع التكرار |
| الاستيراد | `app/ingest/importer.py` | قراءة Excel/CSV → سجل موحّد |
| المعالجة | `app/services/processing.py` | تكرار + أعمار + مراجعة |
| المجموعات | `app/services/grouping.py` | 4 نفس الجنس، العائلة معاً |
| التصدير | `app/services/excel_export.py` | ملف Excel (مقبولون + مستبعدون) |
| التصاريح | `app/services/permits.py` | أرشفة + بصمة SHA-256 + حذف بعد المدة |
| واتساب | `app/services/whatsapp.py` | WhatsApp Cloud API الرسمي + قوالب |
| الأمان | `app/security.py` | argon2 + قفل + جلسة |
| الواجهة | `app/main.py`, `app/templates/` | FastAPI + قوالب |

## التشغيل محلياً (SQLite للتجربة)

```bash
cd pilgrim-admin
python -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt

cp .env.example .env
# ولّد المفاتيح واملأها في .env:
python -c "from cryptography.fernet import Fernet; print('FIELD_ENCRYPTION_KEY=', Fernet.generate_key().decode())"
python -c "import secrets; print('SESSION_SECRET=', secrets.token_urlsafe(48))"
# للتجربة بدون Postgres، اضبط في .env:
#   DATABASE_URL=sqlite:///./data/dev.db

uvicorn app.main:app --reload --host 127.0.0.1 --port 8000
```

ثم افتح <http://127.0.0.1:8000> وادخل بـ `ADMIN_USERNAME` / `ADMIN_PASSWORD` من `.env`.

## التشغيل عبر Docker (التطبيق + Postgres بأمر واحد)

```bash
cd pilgrim-admin
cp .env.example .env
# املأ المفاتيح في .env:
python -c "from cryptography.fernet import Fernet; print('FIELD_ENCRYPTION_KEY=', Fernet.generate_key().decode())"
python -c "import secrets; print('SESSION_SECRET=', secrets.token_urlsafe(48))"
# واضبط POSTGRES_PASSWORD و ADMIN_PASSWORD بقيم قوية

docker compose up --build
```

يرفع هذا خدمتين: `db` (Postgres 16) و`app` (FastAPI). التطبيق ينتظر جهوزية قاعدة
البيانات (healthcheck) ثم ينشئ الجداول وحساب المشرف تلقائياً. الواجهة على
<http://127.0.0.1:8000> (مربوطة بـ localhost فقط؛ ضعها خلف Cloudflare Tunnel في الإنتاج).
الملفات والتصاريح تُحفظ في volume باسم `storage`، وبيانات Postgres في `pgdata`.

> اختُبِر منطق التطبيق وكل الاختبارات (37) على **Postgres 16 حقيقي**، كما جُرّب
> مسار التشغيل (uvicorn + Postgres) عبر HTTP. بناء صورة Docker نفسه يتطلب خدمة
> Docker على جهازك.

## طابور الإشعارات وحالة التسليم (webhook)

**تشغيل الطابور:**
- يدوياً من اللوحة: زر «تشغيل الطابور الآن» (دورة واحدة).
- تلقائياً كخدمة: `python -m app.worker` (يعالج كل `QUEUE_POLL_SECONDS`). في Docker توجد
  خدمة `worker` منفصلة تعمل تلقائياً.

**webhook حالة التسليم** (`/webhooks/whatsapp`):
- في إعدادات Meta، اضبط Callback URL على `https://<نطاقك>/webhooks/whatsapp`
  و Verify Token على قيمة `WHATSAPP_VERIFY_TOKEN`.
- اضبط `WHATSAPP_APP_SECRET` بسرّ تطبيق Meta؛ كل طلب يُتحقَّق من توقيعه
  (`X-Hub-Signature-256`) ويُرفض بدونه (fail-closed).
- عند كل تحديث (sent/delivered/read/failed) يُطابَق عبر message id ويُحدَّث سجل الإشعار،
  وتظهر العدّادات في اللوحة.

> جُرّب هذا كله: تحقّق GET (200/403)، وPOST موقّع (تحديث السجل)، ورفض التوقيع الخاطئ (403)،
> على Postgres حقيقي عبر HTTP.

## النشر الآمن
- خلف **Cloudflare Tunnel + Cloudflare Access**، لا يُنشر على الإنترنت مباشرة.
- Postgres للإنتاج، وبيانات الحساسة في متغيرات بيئة أو مدير أسرار لا في ملفات.
- الملفات المرفوعة والتصاريح تُخزَّن مشفّرة على القرص.

## أعمدة ملف الإدخال المقبولة
مطلوبة: الاسم، الجنسية، الجنس، رقم الجواز.
اختيارية: تاريخ الميلاد، رقم التأشيرة، الجوال/واتساب، العائلة، الموافقة.
تُقبل الأسماء بالعربية أو الإنجليزية (انظر `COLUMN_ALIASES`).
