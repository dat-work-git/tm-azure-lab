import json
from typing import Any

NOISE_KEYS = {"avatarUrl", "version", "pageable", "sort"}
MAX_TOOL_OUTPUT_CHARS = 12_000


def _strip_noise(obj: Any) -> Any:
    if isinstance(obj, dict):
        return {k: _strip_noise(v) for k, v in obj.items() if k not in NOISE_KEYS}
    if isinstance(obj, list):
        return [_strip_noise(item) for item in obj]
    return obj


def shape_tool_output(data: Any, max_chars: int = MAX_TOOL_OUTPUT_CHARS) -> str:
    """Loại bỏ rác kỹ thuật (giữ nguyên toàn bộ field nghiệp vụ) và chặn trần token."""
    cleaned = _strip_noise(data)
    text = json.dumps(cleaned, ensure_ascii=False)
    if len(text) > max_chars:
        return (
            text[:max_chars]
            + "\n...(Đã cắt bớt vì dữ liệu quá dài; hãy lọc hẹp hơn theo ngày hoặc teamId)"
        )
    return text
