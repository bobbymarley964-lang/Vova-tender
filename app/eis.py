import os


class EISNotConfigured(RuntimeError):
    pass


def connector_status():
    enabled = os.getenv("EIS_ENABLED", "false").lower() == "true"
    url = os.getenv("EIS_SERVICE_URL", "").strip()
    token_present = bool(os.getenv("EIS_RECIPIENT_TOKEN", "").strip())

    if enabled and url and token_present:
        return {
            "status": "ready_for_protocol_validation",
            "message": "Endpoint and recipient token are configured. The SOAP request and XML parser still need validation against the current official EIS XSD and instructions."
        }
    missing = []
    if not url:
        missing.append("EIS_SERVICE_URL")
    if not token_present:
        missing.append("EIS_RECIPIENT_TOKEN")
    if not enabled:
        missing.append("EIS_ENABLED=true")
    return {
        "status": "not_configured",
        "missing": missing,
        "message": "Live EIS import is disabled until the recipient registration and current official integration specification are available."
    }


def sync_from_eis():
    status = connector_status()
    if status["status"] != "ready_for_protocol_validation":
        raise EISNotConfigured(status["message"])
    # Do not guess the SOAP envelope, namespaces, XSD element order or token header.
    # Implement the transport/parser only after validating the current official EIS XSD.
    raise EISNotConfigured(
        "Recipient settings are present. The live adapter is waiting for validation "
        "against the current official EIS XSD and service instructions."
    )
