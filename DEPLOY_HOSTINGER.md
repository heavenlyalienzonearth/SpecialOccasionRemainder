# Deploying FastAPI Backend to Hostinger

## Option A: Hostinger VPS (Recommended for SQL Server + Gunicorn/Uvicorn)

1. **Install Python, ODBC Driver 18 for SQL Server, and build tools** (Ubuntu/Debian):
   ```bash
   sudo apt update && sudo apt install -y python3-venv python3-pip unixodbc-dev curl gnupg
   # Follow Microsoft's official apt repo instructions for msodbcsql18
   ```
2. **Clone the repository and create an isolated virtual environment**:
   ```bash
   git clone https://github.com/heavenlyalienzonearth/SpecialOccasionRemainder.git
   cd SpecialOccasionRemainder/backend
   python3 -m venv venv
   source venv/bin/activate
   pip install --upgrade pip
   pip install -r requirements.txt
   ```
3. **Configure environment variables**:
   ```bash
   cp .env.example .env
   nano .env
   ```
   Set `DATABASE_URL` to your SQL Server instance and `SECRET_KEY` to a strong random string (e.g., `openssl rand -hex 32`).
4. **Run Gunicorn with Uvicorn workers**:
   ```bash
   gunicorn main:app \
     --workers 4 \
     --worker-class uvicorn.workers.UvicornWorker \
     --bind 0.0.0.0:8000
   ```
5. **Run as a systemd service & reverse proxy with Nginx**:
   Create `/etc/systemd/system/special-occasion.service` pointing `ExecStart` to `/path/to/backend/venv/bin/gunicorn main:app -w 4 -k uvicorn.workers.UvicornWorker -b 127.0.0.1:8000`, then enable TLS via Certbot + Nginx.

## Option B: Hostinger Python App Manager (Shared/Cloud Hosting)

1. In hPanel, open **Python App** and create a new application with Python 3.9+ and an isolated virtual environment.
2. Upload/pull the `backend/` folder into the app root.
3. Install dependencies inside the panel's virtual environment:
   ```bash
   pip install -r requirements.txt
   ```
4. Set the startup command / ASGI entry point to:
   ```bash
   gunicorn main:app --workers 2 --worker-class uvicorn.workers.UvicornWorker --bind 0.0.0.0:$PORT
   ```
5. Add `DATABASE_URL`, `SECRET_KEY`, and `JWT_ALGORITHM` in the Hostinger environment variables panel.
