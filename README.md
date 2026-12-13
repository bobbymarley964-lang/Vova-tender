# VOVA-TENDER

Backend foundation for a personal procurement-monitoring Android app.

## Current scope
- FastAPI backend
- SQLite for local development
- Initial procurement categories: security and cleaning
- Filters: 44-FZ / 223-FZ, region, keywords and OKPD2
- Duplicate protection by source + external procurement ID
- Separate source adapters so public EIS monitoring does not depend on a personal EIS account.

## Run locally
```bash
python -m venv .venv
source .venv/bin/activate  # Windows: .venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload
```

Open http://127.0.0.1:8000/docs

## EIS: public monitoring vs bulk machine-readable delivery
**Searching and viewing procurement notices already published in the public part of zakupki.gov.ru does not require supplier registration, an electronic signature, or a recipient token.** VOVA-TENDER's first EIS connector is intended to monitor public notices and their public cards/documents only.

The public EIS search page is the canonical human-facing source:
https://zakupki.gov.ru/epz/order/quicksearch/search.html

The separate EIS machine-readable delivery service (СОИ / getDocsIP or getDocsLE) is an optional bulk-delivery channel. It has its own recipient onboarding and authentication requirements. It is not the same thing as registering as a procurement participant and is not required merely to search public notices. We will not make it a prerequisite for the app's public monitoring.

The old FTP approach must not be used. The public connector must use public website functionality, respect its published technical rules and rate limits, and report a source error rather than silently presenting an incomplete result as a complete search.

## Planned public connector
- Search public notices under both 44-FZ and 223-FZ.
- Collect notice number, title, customer, region, initial price, publication/deadline dates, status and public card URL.
- Read public notice details and available attachments where accessible.
- Incremental sync, deduplication and change history.
- Keyword/OKPD2 matching for user-defined categories.
- Never access private accounts, closed documents or participant-only data.

## Environment
Copy `.env.example` to `.env`. No EIS token is required for public search. Never commit credentials.
