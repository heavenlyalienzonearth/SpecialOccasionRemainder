from contextlib import asynccontextmanager
from datetime import date, datetime, timezone
import threading
import time
from typing import Dict, List, Optional

from fastapi import Depends, FastAPI, HTTPException, Query, status
from fastapi.middleware.cors import CORSMiddleware
from sqlalchemy import func, inspect, text
from sqlalchemy.exc import OperationalError
from sqlalchemy.orm import Session

import auth
import models
import schemas
from database import Base, engine, get_db


def _ensure_optional_photo_column():
    """Add nullable photo_base64 column to existing events table if missing."""
    inspector = inspect(engine)
    if "events" not in inspector.get_table_names():
        return
    columns = {col["name"] for col in inspector.get_columns("events")}
    if "photo_base64" not in columns:
        col_type = "NVARCHAR(MAX) NULL" if engine.dialect.name == "mssql" else "TEXT"
        with engine.begin() as conn:
            conn.execute(text(f"ALTER TABLE events ADD photo_base64 {col_type}"))


@asynccontextmanager
async def lifespan(_: FastAPI):
    Base.metadata.create_all(bind=engine)
    _ensure_optional_photo_column()
    yield


app = FastAPI(
    title="Special Occasion Reminder API",
    description="RESTful API for tracking birthdays, anniversaries, and special occasions.",
    version="1.0.0",
    lifespan=lifespan,
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/health", tags=["Health"])
def health_check():
    return {"status": "ok"}


@app.post("/register", response_model=schemas.UserOut, status_code=status.HTTP_201_CREATED, tags=["Auth"])
def register(payload: schemas.UserCreate, db: Session = Depends(get_db)):
    """Create a new user account with a hashed password."""
    normalized_email = payload.email.strip().lower()
    existing = db.query(models.User).filter(models.User.email == normalized_email).first()
    if existing:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="An account with this email already exists.",
        )

    user = models.User(
        name=payload.name.strip(),
        email=normalized_email,
        hashed_password=auth.hash_password(payload.password),
    )
    db.add(user)
    db.commit()
    db.refresh(user)
    return user


@app.post("/login", response_model=schemas.TokenResponse, tags=["Auth"])
def login(payload: schemas.UserLogin, db: Session = Depends(get_db)):
    """Authenticate user credentials and return a JWT access token."""
    normalized_email = payload.email.strip().lower()
    user = db.query(models.User).filter(models.User.email == normalized_email).first()
    if not user or not auth.verify_password(payload.password, user.hashed_password):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid email or password.",
            headers={"WWW-Authenticate": "Bearer"},
        )

    access_token = auth.create_access_token(data={"sub": str(user.id), "email": user.email})
    return schemas.TokenResponse(access_token=access_token, user=user)


@app.post("/forgot-password", response_model=schemas.ForgotPasswordResponse, tags=["Auth"])
def forgot_password(payload: schemas.ForgotPasswordRequest, db: Session = Depends(get_db)):
    """Mock password recovery endpoint."""
    # Always return a generic message to avoid leaking account existence
    _ = db.query(models.User).filter(models.User.email == payload.email.strip().lower()).first()
    return schemas.ForgotPasswordResponse(
        message="If an account with that email exists, password recovery instructions have been sent."
    )


@app.post("/events", response_model=schemas.EventOut, status_code=status.HTTP_201_CREATED, tags=["Events"])
def create_event(
    payload: schemas.EventCreate,
    db: Session = Depends(get_db),
    current_user: models.User = Depends(auth.get_current_user),
):
    """Save a new special occasion for the authenticated user."""
    event = models.Event(
        user_id=current_user.id,
        title=payload.title.strip(),
        description=(payload.description or "").strip(),
        event_date=payload.event_date,
        category=payload.category.strip(),
        photo_base64=payload.photo_base64,
    )
    db.add(event)
    db.commit()
    db.refresh(event)
    return event


@app.get("/events", response_model=List[schemas.EventOut], tags=["Events"])
def get_events(
    db: Session = Depends(get_db),
    current_user: models.User = Depends(auth.get_current_user),
):
    """Retrieve all shared events across all users, sorted alphabetically by title."""
    _ = current_user
    return (
        db.query(models.Event)
        .order_by(func.lower(models.Event.title).asc(), models.Event.title.asc())
        .all()
    )


@app.put("/events/{event_id}", response_model=schemas.EventOut, tags=["Events"])
def update_event(
    event_id: int,
    payload: schemas.EventCreate,
    db: Session = Depends(get_db),
    current_user: models.User = Depends(auth.get_current_user),
):
    """Update an existing special occasion belonging to the authenticated user."""
    event = (
        db.query(models.Event)
        .filter(models.Event.id == event_id, models.Event.user_id == current_user.id)
        .first()
    )
    if not event:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Event not found.",
        )

    event.title = payload.title.strip()
    event.description = (payload.description or "").strip()
    event.event_date = payload.event_date
    event.category = payload.category.strip()
    event.photo_base64 = payload.photo_base64
    db.commit()
    db.refresh(event)
    return event


_location_locks_guard = threading.Lock()
_user_location_locks: Dict[int, threading.Lock] = {}


def _get_user_location_lock(user_id: int) -> threading.Lock:
    """Return a per-user lock so different users never block each other."""
    with _location_locks_guard:
        if user_id not in _user_location_locks:
            _user_location_locks[user_id] = threading.Lock()
        return _user_location_locks[user_id]


@app.post("/locations", response_model=schemas.LocationCreateResponse, tags=["Locations"])
def record_location(
    payload: schemas.LocationCreate,
    db: Session = Depends(get_db),
    current_user: models.User = Depends(auth.get_current_user),
):
    """
    Record a user's coordinates, timestamp, and resolved place name.
    Skips insertion if coordinates match the user's previous record (static user).
    Uses per-user locking and short transactions to prevent multi-user deadlocks.
    """
    rounded_lat = round(payload.latitude, 5)
    rounded_lng = round(payload.longitude, 5)
    coord_str = f"{rounded_lat:.5f}, {rounded_lng:.5f}"
    recorded_dt = payload.recorded_at or datetime.now(timezone.utc)
    if recorded_dt.tzinfo is not None:
        recorded_dt = recorded_dt.astimezone(timezone.utc).replace(tzinfo=None)
    recorded_d = recorded_dt.date()

    user_lock = _get_user_location_lock(current_user.id)
    with user_lock:
        for attempt in range(2):
            try:
                last_loc = (
                    db.query(models.UserLocation)
                    .filter(models.UserLocation.user_id == current_user.id)
                    .order_by(models.UserLocation.recorded_at.desc(), models.UserLocation.id.desc())
                    .first()
                )
                if (
                    last_loc is not None
                    and round(last_loc.latitude, 5) == rounded_lat
                    and round(last_loc.longitude, 5) == rounded_lng
                ):
                    return schemas.LocationCreateResponse(
                        inserted=False,
                        detail="Static location; duplicate skipped.",
                        location=last_loc,
                    )

                new_loc = models.UserLocation(
                    user_id=current_user.id,
                    latitude=rounded_lat,
                    longitude=rounded_lng,
                    coordinates=coord_str,
                    place_name=payload.place_name.strip(),
                    recorded_at=recorded_dt,
                    recorded_date=recorded_d,
                )
                db.add(new_loc)
                db.commit()
                db.refresh(new_loc)
                return schemas.LocationCreateResponse(
                    inserted=True,
                    detail="Location recorded.",
                    location=new_loc,
                )
            except OperationalError as exc:
                db.rollback()
                if attempt == 0 and ("deadlock" in str(exc).lower() or "1205" in str(exc)):
                    time.sleep(0.05)
                    continue
                raise


@app.get("/locations", response_model=List[schemas.LocationOut], tags=["Locations"])
def get_locations(
    visit_date: Optional[date] = Query(default=None, alias="date"),
    db: Session = Depends(get_db),
    current_user: models.User = Depends(auth.get_current_user),
):
    """Retrieve visited locations for the logged-in user, optionally filtered by date."""
    query = db.query(models.UserLocation).filter(models.UserLocation.user_id == current_user.id)
    if visit_date is not None:
        query = query.filter(models.UserLocation.recorded_date == visit_date)
    return query.order_by(models.UserLocation.recorded_at.asc(), models.UserLocation.id.asc()).all()
