from datetime import date, datetime, timezone
from sqlalchemy import Column, Date, DateTime, Float, ForeignKey, Index, Integer, String, Text
from sqlalchemy.orm import relationship

from database import Base


class User(Base):
    """Registered application user."""

    __tablename__ = "users"

    id = Column(Integer, primary_key=True, index=True)
    name = Column(String(120), nullable=False)
    email = Column(String(255), unique=True, index=True, nullable=False)
    hashed_password = Column(String(255), nullable=False)
    created_at = Column(DateTime, default=lambda: datetime.now(timezone.utc), nullable=False)

    events = relationship("Event", back_populates="owner", cascade="all, delete-orphan")
    locations = relationship("UserLocation", back_populates="owner", cascade="all, delete-orphan")


class Event(Base):
    """Special occasion / event belonging to a user."""

    __tablename__ = "events"

    id = Column(Integer, primary_key=True, index=True)
    user_id = Column(Integer, ForeignKey("users.id", ondelete="CASCADE"), nullable=False, index=True)
    title = Column(String(150), nullable=False, index=True)
    description = Column(Text, nullable=True)
    event_date = Column(Date, nullable=False, default=date.today)
    category = Column(String(60), nullable=False, default="Birthday")
    photo_base64 = Column(Text, nullable=True)
    created_at = Column(DateTime, default=lambda: datetime.now(timezone.utc), nullable=False)

    owner = relationship("User", back_populates="events")


class UserLocation(Base):
    """Tracked location coordinates, timestamp, and resolved place name per user."""

    __tablename__ = "user_locations"
    __table_args__ = (
        Index("ix_user_locations_user_recorded_at", "user_id", "recorded_at"),
        Index("ix_user_locations_user_recorded_date", "user_id", "recorded_date"),
    )

    id = Column(Integer, primary_key=True, index=True)
    user_id = Column(Integer, ForeignKey("users.id", ondelete="CASCADE"), nullable=False)
    latitude = Column(Float, nullable=False)
    longitude = Column(Float, nullable=False)
    coordinates = Column(String(64), nullable=False)
    place_name = Column(String(255), nullable=False)
    recorded_at = Column(DateTime, default=lambda: datetime.now(timezone.utc), nullable=False)
    recorded_date = Column(Date, default=date.today, nullable=False)

    owner = relationship("User", back_populates="locations")
