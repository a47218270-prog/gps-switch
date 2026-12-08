"""إعداد الاتصال بقاعدة البيانات وجلسات SQLAlchemy."""

from collections.abc import Iterator

from sqlalchemy import create_engine
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

from .config import get_settings

settings = get_settings()

# SQLite يحتاج معاملاً خاصاً مع FastAPI؛ Postgres لا يحتاجه.
connect_args = {"check_same_thread": False} if settings.database_url.startswith("sqlite") else {}

engine = create_engine(settings.database_url, connect_args=connect_args, pool_pre_ping=True)
SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False)


class Base(DeclarativeBase):
    pass


def get_db() -> Iterator[Session]:
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


def init_db() -> None:
    """ينشئ الجداول إن لم تكن موجودة (مناسب للتطوير؛ في الإنتاج استخدم alembic)."""
    from . import models  # noqa: F401  يضمن تسجيل النماذج

    Base.metadata.create_all(bind=engine)
