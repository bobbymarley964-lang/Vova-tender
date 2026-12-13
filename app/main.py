from fastapi import FastAPI, HTTPException, Query
from .storage import init_db, list_tenders, list_categories
from .eis import connector_status, sync_from_eis, search_public_eis, EISNotConfigured, EISSourceError

app = FastAPI(
    title="VOVA-TENDER API",
    description="Personal procurement monitoring backend",
    version="0.1.0"
)


@app.on_event("startup")
def startup():
    init_db()


@app.get("/health")
def health():
    return {"status": "ok", "app": "VOVA-TENDER"}


@app.get("/api/v1/tenders")
def tenders(
    law: str | None = Query(default=None, pattern="^(44-FZ|223-FZ)$"),
    region: str | None = None,
    category: str | None = None,
    limit: int = Query(default=100, ge=1, le=500)
):
    return {"items": list_tenders(law=law, region=region, category=category, limit=limit)}


@app.get("/api/v1/search")
def public_eis_search(
    keyword: str = Query(min_length=1, max_length=200),
    laws: str = Query(default="44-FZ,223-FZ"),
    limit: int = Query(default=100, ge=1, le=200),
):
    selected_laws = [item.strip() for item in laws.split(",") if item.strip()]
    try:
        return search_public_eis(keyword=keyword, laws=selected_laws, limit=limit)
    except (ValueError, EISSourceError) as exc:
        raise HTTPException(status_code=502, detail=str(exc))


@app.get("/api/v1/categories")
def categories():
    return {"items": list_categories()}


@app.get("/api/v1/sources/eis/status")
def eis_status():
    return connector_status()


@app.post("/api/v1/sources/eis/sync")
def eis_sync():
    try:
        return sync_from_eis()
    except (EISNotConfigured, EISSourceError) as exc:
        raise HTTPException(status_code=503, detail=str(exc))
