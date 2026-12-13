# VOVA-TENDER

Backend foundation for a personal procurement-monitoring Android app.

## Current scope
- FastAPI backend
- SQLite for local development (PostgreSQL-ready configuration)
- Procurement categories: security and cleaning
- Filters: 44-FZ / 223-FZ, region, keywords and OKPD2
- Duplicate protection by source + external procurement ID
- EIS connector status endpoint; live import remains disabled until the official recipient setup and current XSD are validated.

## Run locally
```bash
python -m venv .venv
source .venv/bin/activate  # Windows: .venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload
```

Open http://127.0.0.1:8000/docs

## EIS connection
Since 1 January 2025, machine-readable EIS information/documents are provided through the EIS delivery services instead of the old FTP server. The official EIS information channel identifies getDocsIP for individuals and getDocsLE for legal entities. Recipients must register and authenticate through ESIA and use the current EIS data-format album and delivery-service instructions.

For this personal app, start with the individual recipient route (getDocsIP). Register at the EIS machine-readable data recipient area through the official EIS portal. After registration, keep the recipient token private. Never send it in chat, put it in Android, or commit it to Git.

Copy `.env.example` to `.env` and set the recipient token only in the server environment. Do not enable live sync until the current official XSD and instructions have been checked. The old FTP method must not be used.

## Environment
Copy `.env.example` to `.env`. Never commit real credentials.
