# VOVA-TENDER

Backend foundation for a personal procurement-monitoring Android app.

## Current scope
- FastAPI backend
- SQLite for local development (PostgreSQL-ready configuration)
- Procurement categories: security and cleaning
- Filters: 44-FZ / 223-FZ, region, keywords, OKPD2, price range
- Duplicate protection by source + external procurement ID
- EIS connector interface is deliberately disabled until the official machine-readable data recipient account and current integration specification are configured.

## Run locally
```bash
python -m venv .venv
source .venv/bin/activate  # Windows: .venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload
```

Open http://127.0.0.1:8000/docs

## EIS connection
Since 1 January 2025, machine-readable information/documents are provided through EIS delivery services rather than the old FTP server. The recipient must register and authenticate (ESIA) and use the current EIS data-format album and delivery-service instructions. Do not put ESIA credentials, certificates, or tokens in the Android app or commit them to Git.

Configure the official service only after obtaining the current EIS endpoint, access method, certificate/auth requirements and data-format specification. Until then, the API reports `not_configured`; it does not pretend to import live procurements.

## Environment
Copy `.env.example` to `.env`. Never commit real credentials.
