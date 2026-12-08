"""إعدادات التطبيق — تُقرأ من متغيرات البيئة / ملف .env."""

from functools import lru_cache

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    database_url: str = "sqlite:///./data/dev.db"

    field_encryption_key: str = ""
    session_secret: str = "dev-only-insecure-secret-change-me"

    admin_username: str = "admin"
    admin_password: str = "change_me_now"

    session_max_age_minutes: int = 30
    login_max_attempts: int = 5
    login_lockout_minutes: int = 15

    storage_dir: str = "./data/storage"

    min_age_years: int = 5
    group_size: int = 4
    permit_retention_days: int = 30

    whatsapp_phone_number_id: str = ""
    whatsapp_access_token: str = ""
    whatsapp_api_version: str = "v21.0"
    # رمز تحقّق webhook (تختاره أنت وتضعه في إعدادات Meta) وسرّ التطبيق للتحقق من التوقيع
    whatsapp_verify_token: str = ""
    whatsapp_app_secret: str = ""

    # عامل معالجة الطابور (worker): الفاصل بين الدورات، وعدد الإشعارات في الدورة
    queue_poll_seconds: int = 30
    queue_batch_size: int = 50

    @property
    def whatsapp_enabled(self) -> bool:
        return bool(self.whatsapp_phone_number_id and self.whatsapp_access_token)


@lru_cache
def get_settings() -> Settings:
    return Settings()
