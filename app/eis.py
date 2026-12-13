import os


class EISNotConfigured(RuntimeError):
    pass


def connector_status():
    enabled = os.getenv("EIS_ENABLED", "false").lower() == "true"
    url = os.getenv("EIS_SERVICE_URL", "").strip()
    if enabled and url:
        return {
            "status": "credentials_and_protocol_review_required",
            "message": "Endpoint is set. Verify current EIS recipient registration, authentication, certificates and data-format specification before enabling imports."
        }
    return {
        "status": "not_configured",
        "message": "Live EIS import is not enabled. Register as a recipient of machine-readable EIS data and configure the official service according to the current EIS instructions."
    }


def sync_from_eis():
    status = connector_status()
    if status["status"] != "credentials_and_protocol_review_required":
        raise EISNotConfigured(status["message"])
    # Intentionally no guessed URL, SOAP method, token flow or XML schema.
    # Implement the transport/parser only against the current official EIS specification.
    raise EISNotConfigured(
        "EIS endpoint is configured, but the official transport/authentication adapter "
        "has not yet been implemented against your current EIS recipient specification."
    )
