"""نماذج قاعدة البيانات."""

from __future__ import annotations

import datetime as dt

from sqlalchemy import (
    Boolean,
    Date,
    DateTime,
    ForeignKey,
    Index,
    Integer,
    String,
    Text,
    UniqueConstraint,
    func,
    text,
)
from sqlalchemy.orm import Mapped, mapped_column, relationship

from .db import Base


class Batch(Base):
    """دفعة معتمرين لها نطاق تواريخ ونافذتان منفصلتان للرجال والنساء."""

    __tablename__ = "batches"

    id: Mapped[int] = mapped_column(primary_key=True)
    name: Mapped[str] = mapped_column(String(120), nullable=False)
    status: Mapped[str] = mapped_column(String(20), default="open")  # open|confirmed|closed

    date_from: Mapped[dt.date] = mapped_column(Date, nullable=False)
    date_to: Mapped[dt.date] = mapped_column(Date, nullable=False)

    men_window_from: Mapped[dt.date | None] = mapped_column(Date, nullable=True)
    men_window_to: Mapped[dt.date | None] = mapped_column(Date, nullable=True)
    women_window_from: Mapped[dt.date | None] = mapped_column(Date, nullable=True)
    women_window_to: Mapped[dt.date | None] = mapped_column(Date, nullable=True)

    created_at: Mapped[dt.datetime] = mapped_column(DateTime(timezone=True), server_default=func.now())

    pilgrims: Mapped[list[Pilgrim]] = relationship(back_populates="batch", cascade="all, delete-orphan")
    groups: Mapped[list[Group]] = relationship(back_populates="batch", cascade="all, delete-orphan")


class Group(Base):
    """مجموعة من نفس الجنس (افتراضياً 4 أفراد)."""

    __tablename__ = "groups"

    id: Mapped[int] = mapped_column(primary_key=True)
    batch_id: Mapped[int] = mapped_column(ForeignKey("batches.id"), nullable=False)
    number: Mapped[int] = mapped_column(Integer, nullable=False)
    gender: Mapped[str] = mapped_column(String(1), nullable=False)  # M|F
    created_at: Mapped[dt.datetime] = mapped_column(DateTime(timezone=True), server_default=func.now())

    batch: Mapped[Batch] = relationship(back_populates="groups")
    members: Mapped[list[Pilgrim]] = relationship(back_populates="group")

    __table_args__ = (UniqueConstraint("batch_id", "number", name="uq_group_batch_number"),)


class Pilgrim(Base):
    """سجل معتمر موحّد. رقم الجواز يُخزَّن مشفّراً في passport_enc."""

    __tablename__ = "pilgrims"

    id: Mapped[int] = mapped_column(primary_key=True)
    batch_id: Mapped[int] = mapped_column(ForeignKey("batches.id"), nullable=False)
    group_id: Mapped[int | None] = mapped_column(ForeignKey("groups.id"), nullable=True)

    full_name: Mapped[str] = mapped_column(String(200), nullable=False)
    nationality: Mapped[str] = mapped_column(String(80), nullable=False)
    gender: Mapped[str] = mapped_column(String(1), nullable=False)  # M|F
    birth_date: Mapped[dt.date | None] = mapped_column(Date, nullable=True)

    passport_enc: Mapped[str | None] = mapped_column(Text, nullable=True)  # مشفّر
    passport_fp: Mapped[str] = mapped_column(String(64), nullable=False)  # بصمة لمنع التكرار
    visa_no: Mapped[str | None] = mapped_column(String(60), nullable=True)
    whatsapp: Mapped[str | None] = mapped_column(String(30), nullable=True)
    consent_whatsapp: Mapped[bool] = mapped_column(Boolean, default=False)

    family_key: Mapped[str | None] = mapped_column(String(120), nullable=True)  # لإبقاء العائلة معاً

    excluded: Mapped[bool] = mapped_column(Boolean, default=False)
    exclude_reason: Mapped[str | None] = mapped_column(String(200), nullable=True)

    created_at: Mapped[dt.datetime] = mapped_column(DateTime(timezone=True), server_default=func.now())

    batch: Mapped[Batch] = relationship(back_populates="pilgrims")
    group: Mapped[Group | None] = relationship(back_populates="members")
    permits: Mapped[list[Permit]] = relationship(back_populates="pilgrim", cascade="all, delete-orphan")

    # فريدة فقط بين المقبولين داخل الدفعة (فهرس جزئي)؛ يُسمح بتعدّد المستبعدين
    # (مكرر/دون السن) لتظهر جميعها في ورقة المستبعدين.
    __table_args__ = (
        Index(
            "uq_pilgrim_batch_fp_active",
            "batch_id",
            "passport_fp",
            unique=True,
            sqlite_where=text("excluded = 0"),
            postgresql_where=text("excluded = false"),
        ),
    )


class Permit(Base):
    """تصريح استُلم رسمياً من نسك وأُرشف هنا ببصمة تحقّق. النظام لا يولّد تصاريح."""

    __tablename__ = "permits"

    id: Mapped[int] = mapped_column(primary_key=True)
    pilgrim_id: Mapped[int] = mapped_column(ForeignKey("pilgrims.id"), nullable=False)
    batch_id: Mapped[int] = mapped_column(ForeignKey("batches.id"), nullable=False)

    status: Mapped[str] = mapped_column(String(20), default="not_shown")  # not_shown|ready|sent
    file_path: Mapped[str | None] = mapped_column(Text, nullable=True)
    sha256: Mapped[str | None] = mapped_column(String(64), nullable=True)
    appointment_at: Mapped[dt.datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    note: Mapped[str | None] = mapped_column(String(200), nullable=True)

    created_at: Mapped[dt.datetime] = mapped_column(DateTime(timezone=True), server_default=func.now())

    pilgrim: Mapped[Pilgrim] = relationship(back_populates="permits")


class Notification(Base):
    """طابور إشعارات واتساب مع مفتاح لمنع الإرسال المكرر."""

    __tablename__ = "notifications"

    id: Mapped[int] = mapped_column(primary_key=True)
    pilgrim_id: Mapped[int] = mapped_column(ForeignKey("pilgrims.id"), nullable=False)
    template: Mapped[str] = mapped_column(String(80), nullable=False)
    dedup_key: Mapped[str] = mapped_column(String(120), nullable=False, unique=True)
    status: Mapped[str] = mapped_column(String(20), default="queued")  # queued|sent|failed
    provider_msg_id: Mapped[str | None] = mapped_column(String(120), nullable=True)
    last_error: Mapped[str | None] = mapped_column(String(300), nullable=True)
    # حالة التسليم من webhook واتساب: sent|delivered|read|failed
    delivery_status: Mapped[str | None] = mapped_column(String(20), nullable=True)
    delivery_detail: Mapped[str | None] = mapped_column(String(300), nullable=True)
    delivery_updated_at: Mapped[dt.datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    created_at: Mapped[dt.datetime] = mapped_column(DateTime(timezone=True), server_default=func.now())


class AdminUser(Base):
    """حساب مشرف واحد أو أكثر لتسجيل الدخول للوحة."""

    __tablename__ = "admin_users"

    id: Mapped[int] = mapped_column(primary_key=True)
    username: Mapped[str] = mapped_column(String(80), unique=True, nullable=False)
    password_hash: Mapped[str] = mapped_column(Text, nullable=False)
    failed_attempts: Mapped[int] = mapped_column(Integer, default=0)
    locked_until: Mapped[dt.datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    created_at: Mapped[dt.datetime] = mapped_column(DateTime(timezone=True), server_default=func.now())
