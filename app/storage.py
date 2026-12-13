import json
import os
import sqlite3
from pathlib import Path
from .models import Tender, DEFAULT_CATEGORIES

DB_PATH = os.getenv("DATABASE_PATH", "./data/vova_tender.db")


def connect():
    Path(DB_PATH).parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn


def init_db():
    with connect() as db:
        db.execute("""
            CREATE TABLE IF NOT EXISTS tenders (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source TEXT NOT NULL,
                external_id TEXT NOT NULL,
                law TEXT NOT NULL,
                title TEXT NOT NULL,
                customer TEXT,
                region TEXT,
                price REAL,
                published_at TEXT,
                deadline_at TEXT,
                url TEXT,
                okpd2 TEXT NOT NULL DEFAULT '[]',
                description TEXT,
                UNIQUE(source, external_id)
            )
        """)
        db.execute("""
            CREATE TABLE IF NOT EXISTS categories (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1,
                keywords TEXT NOT NULL,
                okpd2 TEXT NOT NULL
            )
        """)
        for item in DEFAULT_CATEGORIES:
            db.execute(
                """INSERT OR IGNORE INTO categories
                   (id, name, enabled, keywords, okpd2) VALUES (?, ?, ?, ?, ?)""",
                (item["id"], item["name"], 1,
                 json.dumps(item["keywords"], ensure_ascii=False),
                 json.dumps(item["okpd2"], ensure_ascii=False))
            )


def save_tender(tender: Tender):
    data = tender.model_dump()
    data["okpd2"] = json.dumps(data["okpd2"], ensure_ascii=False)
    columns = list(data.keys())
    placeholders = ",".join("?" for _ in columns)
    updates = ",".join(f"{c}=excluded.{c}" for c in columns if c not in ("source", "external_id"))
    with connect() as db:
        db.execute(
            f"INSERT INTO tenders ({','.join(columns)}) VALUES ({placeholders}) "
            f"ON CONFLICT(source, external_id) DO UPDATE SET {updates}",
            [data[c] for c in columns]
        )


def list_tenders(law=None, region=None, category=None, limit=100):
    with connect() as db:
        rows = db.execute("SELECT * FROM tenders ORDER BY published_at DESC LIMIT ?", (limit,)).fetchall()
        tenders = [dict(row) for row in rows]
        if law:
            tenders = [t for t in tenders if t["law"] == law]
        if region:
            tenders = [t for t in tenders if region.lower() in (t["region"] or "").lower()]
        if category:
            with connect() as cat_db:
                cat = cat_db.execute("SELECT keywords FROM categories WHERE id=? AND enabled=1", (category,)).fetchone()
            if cat:
                words = json.loads(cat["keywords"])
                tenders = [t for t in tenders if any(w.lower() in ((t["title"] or "") + " " + (t["description"] or "")).lower() for w in words)]
            else:
                tenders = []
        for tender in tenders:
            tender["okpd2"] = json.loads(tender["okpd2"] or "[]")
        return tenders


def list_categories():
    with connect() as db:
        rows = db.execute("SELECT * FROM categories ORDER BY name").fetchall()
    return [
        {"id": r["id"], "name": r["name"], "enabled": bool(r["enabled"]),
         "keywords": json.loads(r["keywords"]), "okpd2": json.loads(r["okpd2"])}
        for r in rows
    ]
