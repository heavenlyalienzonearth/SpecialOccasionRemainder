# Special Occasion Reminder

End-to-end Birthday & Anniversary tracking system built with **FastAPI + SQL Server** (backend) and **Kotlin MVVM** (Android).

## Project Structure

- `backend/` — FastAPI REST API (`main.py`, `models.py`, `schemas.py`, `database.py`, `auth.py`) with JWT authentication and SQLAlchemy (SQL Server via `pyodbc`).
- `android/` — Kotlin MVVM Android app using Retrofit, Room, EncryptedSharedPreferences, Hilt, Coroutines, ViewBinding, and Material 3.
- `DEPLOY_HOSTINGER.md` — Hostinger VPS / Python App deployment steps with `venv` and Gunicorn + Uvicorn.
- `PLAY_STORE_RELEASE.md` — Signed `.aab` generation and Play Store preparation steps.

## Quick Start (Backend)

```bash
cd backend
python -m venv .venv
# Windows: .venv\Scripts\activate | Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt
cp .env.example .env
uvicorn main:app --reload
```

Run backend tests:
```bash
cd backend
pytest -v
```
