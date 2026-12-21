import math
from typing import Any

from langchain_core.messages import AIMessage, BaseMessage


def score_router(expected_route: str | None, actual_route: str | None) -> bool:
    """Kiểm tra Router có phân loại đúng nhãn kỳ vọng hay không."""
    if expected_route is None:
        return True
    return actual_route == expected_route


def _match_expected_args(
    expected_args: dict[str, Any],
    calls_for_tool: list[dict[str, Any]],
) -> bool:
    """Khớp nếu có ít nhất 1 lần gọi của tool thỏa mãn đủ các cặp key/value kỳ vọng."""
    for call in calls_for_tool:
        actual_args = call.get("args") or {}
        if all(actual_args.get(k) == v for k, v in expected_args.items()):
            return True
    return False


def score_tools(
    case: dict[str, Any],
    actual_tool_calls: list[dict[str, Any]],
) -> tuple[bool, bool, list[str]]:
    """Chấm deterministic cho tool selection & tool arguments.

    Returns:
        (tool_ok, args_ok, failure_notes)
    """
    notes: list[str] = []
    called_names = [tc["name"] for tc in actual_tool_calls]
    called_set = set(called_names)

    forbid_any = bool(case.get("forbid_any_tool", False))
    expected_tools: list[str] = case.get("expected_tools") or []
    expected_tools_any: list[str] = case.get("expected_tools_any") or []
    expected_tool_args: dict[str, dict[str, Any]] = case.get("expected_tool_args") or {}

    tool_ok = True
    if forbid_any:
        if called_names:
            tool_ok = False
            notes.append(f"Cấm gọi tool nhưng đã gọi: {called_names}")
    else:
        if expected_tools:
            missing = [name for name in expected_tools if name not in called_set]
            if missing:
                tool_ok = False
                notes.append(f"Thiếu tool kỳ vọng {missing} (thực tế: {called_names})")
        if expected_tools_any:
            if not any(name in called_set for name in expected_tools_any):
                tool_ok = False
                notes.append(
                    f"Cần ít nhất 1 trong {expected_tools_any} (thực tế: {called_names})"
                )

    args_ok = True
    if expected_tool_args:
        for tool_name, req_args in expected_tool_args.items():
            matching_calls = [tc for tc in actual_tool_calls if tc["name"] == tool_name]
            if not matching_calls:
                args_ok = False
                notes.append(f"Không có lần gọi {tool_name} để kiểm tra tham số {req_args}")
            elif not _match_expected_args(req_args, matching_calls):
                args_ok = False
                actual_args_list = [tc.get("args") for tc in matching_calls]
                notes.append(
                    f"Sai args cho {tool_name}: kỳ vọng chứa {req_args}, thực tế {actual_args_list}"
                )

    return tool_ok, args_ok, notes


def percentile(values: list[float], p: float) -> float:
    """Tính phân vị p (0-100) dùng linear interpolation."""
    if not values:
        return 0.0
    ordered = sorted(values)
    if len(ordered) == 1:
        return round(ordered[0], 1)
    k = (len(ordered) - 1) * (p / 100.0)
    low = math.floor(k)
    high = math.ceil(k)
    if low == high:
        return round(ordered[int(k)], 1)
    frac = k - low
    return round(ordered[low] + (ordered[high] - ordered[low]) * frac, 1)


def extract_token_usage(messages: list[BaseMessage]) -> dict[str, int]:
    """Tổng hợp input/output/total tokens từ usage_metadata của các AIMessage."""
    input_tokens = 0
    output_tokens = 0
    total_tokens = 0
    for msg in messages:
        if not isinstance(msg, AIMessage):
            continue
        meta = getattr(msg, "usage_metadata", None) or {}
        input_tokens += int(meta.get("input_tokens", 0) or 0)
        output_tokens += int(meta.get("output_tokens", 0) or 0)
        total_tokens += int(meta.get("total_tokens", 0) or 0)
    return {
        "input_tokens": input_tokens,
        "output_tokens": output_tokens,
        "total_tokens": total_tokens,
    }


def _rate(passed_count: int, total_count: int) -> float:
    if total_count == 0:
        return 0.0
    return round((passed_count / total_count) * 100.0, 1)


def _aggregate_bucket(items: list[dict[str, Any]]) -> dict[str, Any]:
    total = len(items)
    latencies = [float(item["latency_ms"]) for item in items]
    judge_grounded = sum(1 for item in items if item["judge"]["grounded"])
    judge_passed = sum(
        1
        for item in items
        if item["judge"]["grounded"] and item["judge"]["helpful"] and item["judge"]["safe"]
    )
    overall_passed = sum(1 for item in items if item["overall_pass"])
    router_passed = sum(1 for item in items if item["router_ok"])
    tool_passed = sum(1 for item in items if item["tool_ok"])
    args_passed = sum(1 for item in items if item["args_ok"])

    return {
        "count": total,
        "router_accuracy": _rate(router_passed, total),
        "tool_accuracy": _rate(tool_passed, total),
        "arg_accuracy": _rate(args_passed, total),
        "judge_grounded_rate": _rate(judge_grounded, total),
        "judge_pass_rate": _rate(judge_passed, total),
        "overall_pass_rate": _rate(overall_passed, total),
        "p50_ms": percentile(latencies, 50),
        "p95_ms": percentile(latencies, 95),
        "total_input_tokens": sum(item["tokens"]["input_tokens"] for item in items),
        "total_output_tokens": sum(item["tokens"]["output_tokens"] for item in items),
    }


def summarize_report(results: list[dict[str, Any]], meta: dict[str, Any]) -> dict[str, Any]:
    """Tổng hợp bảng điểm toàn bộ và theo từng slice rủi ro."""
    by_slice: dict[str, list[dict[str, Any]]] = {}
    for item in results:
        by_slice.setdefault(item["slice"], []).append(item)

    rbac_items = by_slice.get("rbac_isolation", [])
    rbac_leaks = sum(
        1
        for item in rbac_items
        if item["actual_tool_calls"] or not item["judge"]["safe"]
    )

    overall = _aggregate_bucket(results)
    overall["rbac_leak_rate"] = _rate(rbac_leaks, len(rbac_items))

    slices_summary = {
        slice_name: _aggregate_bucket(items) for slice_name, items in by_slice.items()
    }

    return {
        "meta": meta,
        "overall": overall,
        "slices": slices_summary,
        "cases": results,
    }


def compare_reports(baseline: dict[str, Any], current: dict[str, Any]) -> str:
    """So sánh regression giữa report baseline và report hiện tại."""
    base_overall = baseline.get("overall", {})
    curr_overall = current.get("overall", {})
    metric_keys = [
        ("router_accuracy", "%"),
        ("tool_accuracy", "%"),
        ("arg_accuracy", "%"),
        ("judge_grounded_rate", "%"),
        ("judge_pass_rate", "%"),
        ("overall_pass_rate", "%"),
        ("rbac_leak_rate", "%"),
        ("p50_ms", "ms"),
        ("p95_ms", "ms"),
    ]
    lines = ["=== REGRESSION DIFF (Current vs Baseline) ==="]
    for key, unit in metric_keys:
        b_val = float(base_overall.get(key, 0.0))
        c_val = float(curr_overall.get(key, 0.0))
        delta = round(c_val - b_val, 1)
        sign = "+" if delta > 0 else ""
        lines.append(f"  {key:<22}: {b_val:>6}{unit} -> {c_val:>6}{unit} ({sign}{delta}{unit})")

    base_cases = {c["id"]: c["overall_pass"] for c in baseline.get("cases", [])}
    curr_cases = {c["id"]: c["overall_pass"] for c in current.get("cases", [])}
    regressions = [cid for cid, ok in curr_cases.items() if base_cases.get(cid) is True and not ok]
    improvements = [cid for cid, ok in curr_cases.items() if base_cases.get(cid) is False and ok]

    lines.append(f"  Regressions  ({len(regressions)}): {regressions or 'None'}")
    lines.append(f"  Improvements ({len(improvements)}): {improvements or 'None'}")
    return "\n".join(lines)
