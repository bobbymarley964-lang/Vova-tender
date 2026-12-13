"""Public EIS RSS connector.

The EIS public advanced-search page exposes RSS for configured searches. We use
only RSS URLs copied/generated from that public search interface; no private
API, supplier login, recipient token, or legacy FTP is used.
"""
from __future__ import annotations

import email.utils
import html
import os
import re
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from urllib.parse import urlencode

import requests

from .models import Tender
from .storage import save_tender

EIS_RSS_BASE = "https://zakupki.gov.ru/epz/order/extendedsearch/rss.html"
USER_AGENT = "VOVA-TENDER/0.1 (personal procurement monitor)"
TIMEOUT = 25


class EISNotConfigured(RuntimeError):
    pass


class EISSourceError(RuntimeError):
    pass


def _configured_feeds() -> list[str]:
    raw = os.getenv("EIS_RSS_URLS", "").strip()
    return [u.strip() for u in raw.split(";") if u.strip()]


def build_rss_url(keyword: str) -> str:
    """Build a basic public keyword RSS URL; advanced filters can be copied from EIS."""
    params = {
        "searchString": keyword,
        "morphology": "on",
        "pageNumber": "1",
    }
    return EIS_RSS_BASE + "?" + urlencode(params)


def connector_status():
    feeds = _configured_feeds()
    return {
        "status": "ready" if feeds else "needs_rss_feeds",
        "authentication_required": False,
        "feed_count": len(feeds),
        "message": (
            "Public EIS RSS feeds are configured. Synchronization reads only public RSS."
            if feeds else
            "Public monitoring needs RSS feed URLs from EIS advanced search. No supplier registration or EIS recipient token is required."
        ),
        "rss_help_url": "https://zakupki.gov.ru/epz/order/extendedsearch/search.html",
    }


def _text(node, names: tuple[str, ...]) -> str | None:
    for name in names:
        found = node.find(name)
        if found is not None and found.text:
            return html.unescape(found.text.strip())
    # RSS namespaces are uncommon but tolerate them.
    for found in node.iter():
        if found.tag.rsplit("}", 1)[-1] in names and found.text:
            return html.unescape(found.text.strip())
    return None


def _parse_date(value: str | None) -> str | None:
    if not value:
        return None
    try:
        dt = email.utils.parsedate_to_datetime(value)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=timezone.utc)
        return dt.astimezone(timezone.utc).isoformat()
    except (TypeError, ValueError, OverflowError):
        return value


def _law_from_text(text: str) -> str | None:
    normalized = text.lower().replace(" ", "").replace("ё", "е")
    if "44-фз" in normalized or "44fz" in normalized:
        return "44-FZ"
    if "223-фз" in normalized or "223fz" in normalized:
        return "223-FZ"
    return None


def _price(text: str) -> float | None:
    match = re.search(r"(?:начальн\w*\s+цен\w*|нмцк|цена\s+контракт\w*)[^0-9]{0,40}([0-9][0-9\s]*(?:[,.][0-9]{1,2})?)", text, re.I)
    if not match:
        return None
    try:
        return float(match.group(1).replace(" ", "").replace(",", "."))
    except ValueError:
        return None


def _parse_feed(xml_text: str, law_hint: str | None = None) -> list[Tender]:
    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError as exc:
        raise EISSourceError(f"EIS returned invalid RSS/XML: {exc}") from exc

    items = [n for n in root.iter() if n.tag.rsplit("}", 1)[-1] in ("item", "entry")]
    parsed: list[Tender] = []
    for item in items:
        title = _text(item, ("title",))
        link = _text(item, ("link",))
        if not link:
            for child in item:
                if child.tag.rsplit("}", 1)[-1] == "link":
                    link = child.attrib.get("href")
                    if link:
                        break
        guid = _text(item, ("guid", "id"))
        description = _text(item, ("description", "summary", "content")) or ""
        if not title:
            continue
        link = link or guid
        identity = guid or link
        if not identity:
            continue
        full_text = f"{title} {description}"
        law = _law_from_text(full_text)
        # RSS does not always include the law label. Preserve the record as
        # UNKNOWN instead of guessing; clients can distinguish it explicitly.
        law = law or law_hint or "UNKNOWN"
        number_match = re.search(r"\b\d{10,25}\b", identity)
        external_id = number_match.group(0) if number_match else identity
        parsed.append(Tender(
            source="eis_rss",
            external_id=external_id,
            law=law,
            title=title[:1000],
            customer=None,
            region=None,
            price=_price(full_text),
            published_at=_parse_date(_text(item, ("pubDate", "published", "updated"))),
            deadline_at=None,
            url=link,
            okpd2=[],
            description=description[:10000] or None,
        ))
    return parsed


def sync_from_eis():
    feeds = _configured_feeds()
    if not feeds:
        raise EISNotConfigured(
            "No EIS RSS feeds configured. Create a public RSS feed in EIS advanced search and set EIS_RSS_URLS. "
            "This does not require supplier registration or an EIS recipient token."
        )

    session = requests.Session()
    session.headers.update({"User-Agent": USER_AGENT, "Accept": "application/rss+xml, application/xml, text/xml"})
    fetched = 0
    saved = 0
    skipped = 0
    errors = []

    for index, url in enumerate(feeds):
        if not url.startswith("https://zakupki.gov.ru/"):
            errors.append(f"Feed {index + 1}: only zakupki.gov.ru HTTPS RSS URLs are accepted")
            continue
        try:
            response = session.get(url, timeout=TIMEOUT)
            response.raise_for_status()
            records = _parse_feed(response.text)
            fetched += len(records)
            for record in records:
                try:
                    save_tender(record)
                    saved += 1
                except Exception:
                    skipped += 1
            # Be polite to the public portal when multiple feeds are configured.
            if index < len(feeds) - 1:
                time.sleep(1.0)
        except requests.RequestException as exc:
            errors.append(f"Feed {index + 1}: {type(exc).__name__}: {exc}")
        except EISSourceError as exc:
            errors.append(f"Feed {index + 1}: {exc}")

    if errors and not fetched:
        raise EISSourceError("; ".join(errors))
    return {
        "status": "partial" if errors else "ok",
        "feeds_checked": len(feeds),
        "records_fetched": fetched,
        "records_saved_or_updated": saved,
        "records_skipped": skipped,
        "errors": errors,
        "note": "RSS fields are limited; missing law is marked UNKNOWN and missing region/customer/deadline values are left blank rather than guessed.",
    }


def search_public_eis(keyword: str, laws: list[str], limit: int = 100):
    """Search public EIS RSS from the backend, not from the user's Android device."""
    if not keyword.strip():
        raise ValueError("Search keyword must not be empty")
    if not laws:
        raise ValueError("Select at least one procurement law")

    session = requests.Session()
    session.headers.update({
        "User-Agent": USER_AGENT,
        "Accept": "application/rss+xml, application/xml, text/xml, */*",
    })
    found: list[Tender] = []
    errors: list[str] = []
    for law in laws:
        if law not in ("44-FZ", "223-FZ"):
            errors.append(f"Unsupported law: {law}")
            continue
        params = {
            "searchString": keyword.strip(),
            "morphology": "on",
            "pageNumber": "1",
            "fz44" if law == "44-FZ" else "fz223": "on",
        }
        url = EIS_RSS_BASE + "?" + urlencode(params)
        try:
            response = session.get(url, timeout=TIMEOUT)
            response.raise_for_status()
            found.extend(_parse_feed(response.text, law_hint=law))
        except requests.RequestException as exc:
            errors.append(f"{law}: {type(exc).__name__}: {exc}")
        except EISSourceError as exc:
            errors.append(f"{law}: {exc}")

    unique = {item.external_id: item for item in found}
    items = list(unique.values())[:limit]
    if not items and errors:
        raise EISSourceError("; ".join(errors))
    return {
        "status": "partial" if errors else "ok",
        "keyword": keyword.strip(),
        "laws": laws,
        "count": len(items),
        "items": [item.model_dump() for item in items],
        "errors": errors,
        "source": "public EIS RSS",
        "region_filter_note": "RSS may not contain region; region filtering is best-effort only.",
    }
