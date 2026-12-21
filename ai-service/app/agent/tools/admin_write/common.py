from typing import Any


def extract_decision(resume_payload: Any) -> str:
    """Chuẩn hóa quyết định APPROVE/REJECT từ payload Command(resume=...)."""
    if isinstance(resume_payload, dict):
        return str(resume_payload.get("decision", "")).strip().upper()
    return str(resume_payload).strip().upper()
