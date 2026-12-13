import os


class EISNotConfigured(RuntimeError):
    pass


def connector_status():
    enabled = os.getenv("EIS_PUBLIC_ENABLED", "true").lower() == "true"
    if enabled:
        return {
            "status": "public_source_selected",
            "authentication_required": False,
            "message": "Public EIS notices can be monitored without supplier registration or a recipient token. The public search adapter still needs implementation and live endpoint verification."
        }
    return {
        "status": "disabled",
        "authentication_required": False,
        "message": "Public EIS monitoring is disabled by configuration."
    }


def sync_from_eis():
    status = connector_status()
    if status["status"] != "public_source_selected":
        raise EISNotConfigured(status["message"])
    # The public EIS search adapter must be implemented against verified
    # public search requests and response formats. Do not invent private API
    # endpoints or use the authenticated bulk-delivery service here.
    raise EISNotConfigured(
        "Public EIS source is selected. Live sync will be enabled after the "
        "public search request/response format and rate limits are verified."
    )
