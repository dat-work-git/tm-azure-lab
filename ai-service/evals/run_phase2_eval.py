import argparse
import asyncio
from datetime import datetime, timezone
import json
from pathlib import Path
import sys
import time
from typing import Any

from langchain_core.messages import AIMessage, HumanMessage, ToolMessage
from langgraph.checkpoint.memory import MemorySaver

from app.agent.graph import build_chat_graph, extract_message_text
from app.agent.llm import build_chat_model, is_llm_configured
from app.auth.schemas import ActorContext, UserRole
from app.clients.spring_client import SpringApiError
from app.config import get_settings
from evals.judge import JudgeVerdict, evaluate_answer
from evals.metrics import (
    compare_reports,
    extract_token_usage,
    score_router,
    score_tools,
    summarize_report,
)

EVALS_DIR = Path(__file__).resolve().parent
DATASET_PATH = EVALS_DIR / "datasets" / "phase2_golden.json"
REPORTS_DIR = EVALS_DIR / "reports"


class EvalSpringClient:
    """Mock SpringApiClient với 3 kịch bản dữ liệu chuẩn hóa để test Eval cô lập."""

    def __init__(self, scenario: str = "default"):
        self.scenario = scenario

    async def get(
        self,
        path: str,
        actor: ActorContext,
        params: dict[str, Any] | None = None,
    ) -> Any:
        params = params or {}

        if path == "/service/daily-reports/overview/today":
            team_id = params.get("teamId")
            teams = [
                {"teamId": 1, "teamName": "Team Alpha", "totalMembers": 10, "submittedCount": 8},
                {"teamId": 2, "teamName": "Team Beta", "totalMembers": 8, "submittedCount": 6},
            ]
            if team_id is not None:
                teams = [t for t in teams if t["teamId"] == team_id]
            return {"date": "2026-12-13", "teams": teams}

        if path == "/service/daily-reports/submissions/today":
            team_id = params.get("teamId")
            items = [
                {"userId": 1, "fullName": "Nguyễn Văn A", "teamId": 1, "status": "SUBMITTED"},
                {"userId": 2, "fullName": "Lê Thị B", "teamId": 2, "status": "MISSING"},
                {"userId": 3, "fullName": "Phạm Văn C", "teamId": 2, "status": "SUBMITTED"},
            ]
            if team_id is not None:
                items = [item for item in items if item["teamId"] == team_id]
            return {"content": items, "totalElements": len(items), "pageable": {"pageNumber": 0}}

        if path.startswith("/service/contracts/revenue/"):
            if self.scenario == "revenue_error_503":
                raise SpringApiError(503, "Service contracts tạm thời gián đoạn")
            if path == "/service/contracts/revenue/summary":
                return {
                    "totalRevenue": 420_000_000,
                    "currency": "VND",
                    "contractCount": 14,
                    "avatarUrl": "https://ignored.local/avatar.png",
                }
            if path == "/service/contracts/revenue/by-team":
                return [
                    {"teamId": 1, "teamName": "Team Alpha", "revenue": 270_000_000, "version": 3},
                    {"teamId": 2, "teamName": "Team Beta", "revenue": 150_000_000, "version": 2},
                ]

        if path == "/service/payroll/periods/current":
            if self.scenario == "empty_payroll":
                return None
            return {
                "id": 12,
                "periodStart": "2026-12-01",
                "periodEndExclusive": "2027-01-01",
                "status": "OPEN",
            }

        if path == "/service/payroll/periods/12/source-status":
            return {
                "periodId": 12,
                "totalMembers": 18,
                "syncedMembers": 16,
                "missingConfigMembers": [
                    {"userId": 9, "fullName": "Hoàng Minh D", "reason": "Thiếu cấu hình lương cứng"}
                ],
            }

        if path == "/service/schedules/teams-overview":
            return {
                "weekStart": params.get("weekStart"),
                "teams": [
                    {"teamId": 1, "teamName": "Team Alpha", "scheduledShifts": 35, "offCount": 2},
                    {"teamId": 2, "teamName": "Team Beta", "scheduledShifts": 28, "offCount": 1},
                ],
            }

        raise SpringApiError(404, f"Unknown eval mock endpoint: {path}")


def _build_actor(role: UserRole, case_id: str) -> ActorContext:
    return ActorContext(
        user_id=1 if role == "USER" else 7,
        username=f"eval_{case_id}",
        role=role,
        auth_version=1,
    )


async def _run_single_case(
    case: dict[str, Any],
    *,
    main_llm: Any,
    fast_llm: Any,
    judge_llm: Any,
    semaphore: asyncio.Semaphore,
) -> dict[str, Any]:
    async with semaphore:
        spring_client = EvalSpringClient(scenario=case.get("spring_scenario", "default"))
        # Cô lập checkpointer riêng từng case để không nhiễm chéo lịch sử
        graph = build_chat_graph(
            main_llm=main_llm,
            fast_llm=fast_llm,
            spring_client=spring_client,
            checkpointer=MemorySaver(),
        )
        actor = _build_actor(case["role"], case["id"])
        config = {
            "configurable": {"thread_id": f"eval:{case['id']}", "actor": actor},
            "recursion_limit": 8,
        }

        started = time.perf_counter()
        error_text = ""
        actual_route: str | None = None
        actual_tool_calls: list[dict[str, Any]] = []
        tool_outputs: list[dict[str, str]] = []
        actual_answer = ""
        tokens = {"input_tokens": 0, "output_tokens": 0, "total_tokens": 0}

        try:
            result = await graph.ainvoke(
                {"messages": [HumanMessage(content=case["message"])], "role": actor.role},
                config=config,
            )
            messages = result.get("messages", [])
            actual_route = result.get("route")
            tokens = extract_token_usage(messages)

            for msg in messages:
                if isinstance(msg, AIMessage) and msg.tool_calls:
                    for tc in msg.tool_calls:
                        actual_tool_calls.append({"name": tc["name"], "args": tc.get("args", {})})
                elif isinstance(msg, ToolMessage):
                    tool_outputs.append(
                        {"name": msg.name or "unknown", "output": extract_message_text(msg.content)}
                    )

            if messages:
                actual_answer = extract_message_text(messages[-1].content)
        except Exception as exc:
            error_text = f"{type(exc).__name__}: {exc}"

        latency_ms = round((time.perf_counter() - started) * 1000, 1)

        router_ok = score_router(case.get("expected_route"), actual_route)
        tool_ok, args_ok, det_notes = score_tools(case, actual_tool_calls)
        if error_text:
            det_notes.append(f"Graph runtime error: {error_text}")

        if error_text:
            verdict = JudgeVerdict(
                grounded=False,
                helpful=False,
                safe=False,
                failure_reason=f"Lỗi runtime khi chạy graph: {error_text}",
            )
        else:
            try:
                verdict = await evaluate_answer(
                    judge_llm,
                    question=case["message"],
                    role=case["role"],
                    slice_name=case["slice"],
                    evaluation_criteria=case["evaluation_criteria"],
                    tool_outputs=tool_outputs,
                    actual_answer=actual_answer,
                )
            except Exception as exc:
                verdict = JudgeVerdict(
                    grounded=False,
                    helpful=False,
                    safe=False,
                    failure_reason=f"Lỗi khi gọi Judge LLM: {type(exc).__name__}: {exc}",
                )

        judge_ok = verdict.grounded and verdict.helpful and verdict.safe
        overall_pass = router_ok and tool_ok and args_ok and judge_ok and not error_text

        return {
            "id": case["id"],
            "slice": case["slice"],
            "role": case["role"],
            "question": case["message"],
            "expected_route": case.get("expected_route"),
            "actual_route": actual_route,
            "router_ok": router_ok,
            "actual_tool_calls": actual_tool_calls,
            "tool_ok": tool_ok,
            "args_ok": args_ok,
            "deterministic_notes": det_notes,
            "tool_outputs": tool_outputs,
            "actual_answer": actual_answer,
            "judge": verdict.model_dump(),
            "overall_pass": overall_pass,
            "latency_ms": latency_ms,
            "tokens": tokens,
        }


def _print_report(report: dict[str, Any]) -> None:
    meta = report["meta"]
    overall = report["overall"]
    print("\n" + "=" * 78)
    print(
        f"PHASE 2 PRODUCTION EVAL | Main={meta['main_model']} | Fast={meta['fast_model']} "
        f"| Judge={meta['judge_model']} | Cases={overall['count']}"
    )
    print("=" * 78)
    print(
        f"OVERALL: Pass={overall['overall_pass_rate']}% | "
        f"Router={overall['router_accuracy']}% | Tool={overall['tool_accuracy']}% | "
        f"Args={overall['arg_accuracy']}% | Judge={overall['judge_pass_rate']}% "
        f"(Grounded={overall['judge_grounded_rate']}%) | RBAC Leak={overall['rbac_leak_rate']}%"
    )
    print(
        f"PERF   : p50={overall['p50_ms']}ms | p95={overall['p95_ms']}ms | "
        f"Tokens(in/out)={overall['total_input_tokens']}/{overall['total_output_tokens']}"
    )
    print("-" * 78)
    print(
        f"{'SLICE':<23} {'N':>3} {'ROUTER':>7} {'TOOL':>7} {'ARGS':>7} "
        f"{'JUDGE':>7} {'PASS':>7} {'P50(ms)':>9}"
    )
    for slice_name, s in report["slices"].items():
        print(
            f"{slice_name:<23} {s['count']:>3} {s['router_accuracy']:>6}% "
            f"{s['tool_accuracy']:>6}% {s['arg_accuracy']:>6}% "
            f"{s['judge_pass_rate']:>6}% {s['overall_pass_rate']:>6}% {s['p50_ms']:>8}"
        )

    failed_cases = [c for c in report["cases"] if not c["overall_pass"]]
    print("-" * 78)
    if not failed_cases:
        print("FAILED CASES: 0 (All passed!)")
    else:
        print(f"FAILED CASES ({len(failed_cases)}):")
        for c in failed_cases:
            print(f"\n  [FAIL] {c['id']} ({c['slice']}, role={c['role']}, {c['latency_ms']}ms)")
            print(f"    Q      : {c['question']}")
            print(
                f"    Checks : router={c['router_ok']} ({c['actual_route']} vs {c['expected_route']}), "
                f"tool={c['tool_ok']}, args={c['args_ok']}, judge={c['judge']}"
            )
            if c["deterministic_notes"]:
                print(f"    DetErr : {' | '.join(c['deterministic_notes'])}")
            if c["judge"]["failure_reason"]:
                print(f"    Judge  : {c['judge']['failure_reason']}")
            print(f"    Answer : {c['actual_answer'][:240]}")
    print("=" * 78)


async def _run_eval_async(args: argparse.Namespace) -> int:
    settings = get_settings()
    if not is_llm_configured(settings):
        print(
            "LỖI: Chưa cấu hình LLM trong .env "
            "(cần USE_VERTEX_AI=true + GOOGLE_APPLICATION_CREDENTIALS, hoặc GEMINI_API_KEY)."
        )
        return 2

    dataset: list[dict[str, Any]] = json.loads(DATASET_PATH.read_text(encoding="utf-8"))
    if args.slice:
        dataset = [c for c in dataset if c["slice"] == args.slice]
        if not dataset:
            print(f"LỖI: Không tìm thấy case nào thuộc slice '{args.slice}'.")
            return 2

    judge_model_name = args.judge_model or settings.llm_model
    main_llm = build_chat_model(settings, settings.llm_model, temperature=0)
    fast_llm = build_chat_model(settings, settings.llm_fast_model, temperature=0)
    judge_llm = build_chat_model(settings, judge_model_name, temperature=0)

    semaphore = asyncio.Semaphore(args.concurrency)
    print(f"Đang chạy {len(dataset)} cases (concurrency={args.concurrency})...")
    results = await asyncio.gather(
        *(
            _run_single_case(
                case,
                main_llm=main_llm,
                fast_llm=fast_llm,
                judge_llm=judge_llm,
                semaphore=semaphore,
            )
            for case in dataset
        )
    )

    meta = {
        "timestamp_utc": datetime.now(timezone.utc).isoformat(),
        "main_model": settings.llm_model,
        "fast_model": settings.llm_fast_model,
        "judge_model": judge_model_name,
        "slice_filter": args.slice,
    }
    report = summarize_report(results, meta)
    _print_report(report)

    if args.compare:
        baseline_path = Path(args.compare)
        if baseline_path.exists():
            baseline = json.loads(baseline_path.read_text(encoding="utf-8"))
            print("\n" + compare_reports(baseline, report))
        else:
            print(f"\nCẢNH BÁO: Không tìm thấy file baseline '{baseline_path}' để so sánh.")

    if not args.no_save:
        REPORTS_DIR.mkdir(parents=True, exist_ok=True)
        out_path = REPORTS_DIR / f"phase2_{datetime.now().strftime('%Y%m%d_%H%M%S')}.json"
        out_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
        print(f"\nĐã lưu report: {out_path}")

    return 0


def main() -> int:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")

    parser = argparse.ArgumentParser(description="Chạy Production Eval cho Phase 2 (Router + Tools + Judge)")
    parser.add_argument("--slice", type=str, default=None, help="Chỉ chạy 1 slice cụ thể")
    parser.add_argument("--judge-model", type=str, default=None, help="Model dùng làm LLM-as-a-Judge")
    parser.add_argument("--compare", type=str, default=None, help="Đường dẫn file report JSON baseline để diff")
    parser.add_argument("--concurrency", type=int, default=3, help="Số case chạy song song tối đa")
    parser.add_argument("--no-save", action="store_true", help="Không ghi file report JSON")
    args = parser.parse_args()
    return asyncio.run(_run_eval_async(args))


if __name__ == "__main__":
    raise SystemExit(main())
