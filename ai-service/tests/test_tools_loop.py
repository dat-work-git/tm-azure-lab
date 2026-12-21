import asyncio
import json
from typing import Any
import uuid

from fastapi.testclient import TestClient
from langchain_core.messages import AIMessage, BaseMessage, HumanMessage, ToolMessage
import pytest

from app.agent.graph import build_chat_graph
from app.agent.router import RouteDecision
from app.agent.tools.registry import ToolRegistry
from app.auth.dependencies import get_current_actor
from app.auth.schemas import ActorContext
from app.clients.spring_client import SpringApiError
from app.dependencies import get_chat_graph
from app.main import app


class _FakeSpringClient:
    def __init__(self, *, raise_error: SpringApiError | None = None):
        self.calls: list[tuple[str, int, dict[str, Any] | None]] = []
        self._raise_error = raise_error

    async def get(self, path: str, actor: ActorContext, params: dict[str, Any] | None = None) -> Any:
        self.calls.append((path, actor.user_id, params))
        if self._raise_error is not None:
            raise self._raise_error
        if path == "/service/contracts/revenue/summary":
            return {"totalRevenue": 250_000_000, "avatarUrl": "https://ignored"}
        if path == "/service/contracts/revenue/by-team":
            return [{"teamName": "Team A", "revenue": 150_000_000, "version": 9}]
        if path == "/service/payroll/periods/current":
            return {"id": 8, "periodStart": "2026-12-01"}
        if path == "/service/payroll/periods/8/source-status":
            return {"periodId": 8, "missingMembers": ["Minh Nguyễn"]}
        if path == "/service/schedules/teams-overview":
            return {"weekStart": (params or {}).get("weekStart"), "teams": [{"name": "Team A", "avatarUrl": "drop"}]}
        return {}


class _FakeRouterRunnable:
    def __init__(self, router_llm):
        self._router_llm = router_llm

    async def ainvoke(self, messages: list[BaseMessage]) -> RouteDecision:
        self._router_llm.calls.append(list(messages))
        return RouteDecision(route="operational", reason="Hỏi số liệu vận hành.")


class _FakeRouterLlm:
    def __init__(self):
        self.calls: list[list[BaseMessage]] = []

    def with_structured_output(self, schema):
        return _FakeRouterRunnable(self)


class _ScriptedBoundModel:
    def __init__(self, parent_llm):
        self._parent = parent_llm

    async def ainvoke(self, messages: list[BaseMessage]) -> AIMessage:
        self._parent.calls.append(list(messages))
        idx = len(self._parent.calls) - 1
        template = self._parent.scripted_replies[min(idx, len(self._parent.scripted_replies) - 1)]
        # Mỗi lượt LLM thật luôn sinh AIMessage mới với id khác nhau (tránh add_messages ghi đè)
        return template.model_copy(update={"id": f"ai_{uuid.uuid4()}"})


class _ScriptedToolLlm:
    def __init__(self, scripted_replies: list[AIMessage]):
        self.scripted_replies = scripted_replies
        self.calls: list[list[BaseMessage]] = []
        self.bound_tool_names: list[list[str]] = []

    def bind_tools(self, tools):
        self.bound_tool_names.append([t.name for t in tools])
        return _ScriptedBoundModel(self)

    async def ainvoke(self, messages: list[BaseMessage]) -> AIMessage:
        self.calls.append(list(messages))
        idx = len(self.calls) - 1
        template = self.scripted_replies[min(idx, len(self.scripted_replies) - 1)]
        return template.model_copy(update={"id": f"ai_{uuid.uuid4()}"})


def _admin_actor() -> ActorContext:
    return ActorContext(user_id=7, username="admin_a", role="ADMIN", auth_version=1)


def test_parallel_multi_tool_loop_and_used_tools():
    spring = _FakeSpringClient()
    fast_llm = _FakeRouterLlm()
    main_llm = _ScriptedToolLlm([
        AIMessage(
            content="",
            tool_calls=[
                {"id": "call_1", "name": "get_revenue_report", "args": {}},
                {"id": "call_2", "name": "get_current_payroll_status", "args": {}},
            ],
        ),
        AIMessage(content="Doanh thu 250tr; kỳ lương 8 thiếu Minh Nguyễn."),
    ])
    graph = build_chat_graph(main_llm=main_llm, fast_llm=fast_llm, spring_client=spring)

    app.dependency_overrides[get_current_actor] = _admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph
    try:
        with TestClient(app) as client:
            response = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-10", "message": "Báo cáo doanh thu và kỳ lương"},
            )
        assert response.status_code == 200
        body = response.json()
        assert body["status"] == "COMPLETED"
        assert body["message"] == "Doanh thu 250tr; kỳ lương 8 thiếu Minh Nguyễn."
        assert body["used_tools"] == ["get_revenue_report", "get_current_payroll_status"]

        called_paths = [c[0] for c in spring.calls]
        assert "/service/contracts/revenue/summary" in called_paths
        assert "/service/contracts/revenue/by-team" in called_paths
        assert "/service/payroll/periods/current" in called_paths
        assert "/service/payroll/periods/8/source-status" in called_paths
        # Noise bị loại bỏ trước khi đưa vào ToolMessage
        turn2_msgs = main_llm.calls[1]
        tool_msgs = [m for m in turn2_msgs if isinstance(m, ToolMessage)]
        assert len(tool_msgs) == 2
        assert "avatarUrl" not in tool_msgs[0].content
        assert "version" not in tool_msgs[0].content
    finally:
        app.dependency_overrides.clear()


def test_user_role_receives_no_admin_tools():
    spring = _FakeSpringClient()
    registry = ToolRegistry(spring)
    assert [t.name for t in registry.get_tools("ADMIN")] == [
        "get_today_daily_reports",
        "get_revenue_report",
        "get_current_payroll_status",
        "get_schedule_overview",
        "mark_schedule_entry_off",
        "update_contract_commission_collected",
        "update_contract_note",
    ]
    assert registry.get_tools("USER") == []

    fast_llm = _FakeRouterLlm()
    main_llm = _ScriptedToolLlm([AIMessage(content="Xin chào nhân viên.")])
    graph = build_chat_graph(main_llm=main_llm, fast_llm=fast_llm, spring_client=spring)

    asyncio.run(
        graph.ainvoke(
            {"messages": [HumanMessage(content="Xem doanh thu công ty")], "role": "USER"},
            config={"configurable": {"thread_id": "user:99", "actor": _admin_actor()}},
        )
    )
    assert main_llm.bound_tool_names == []


def test_router_filters_out_tool_messages_on_next_turn():
    spring = _FakeSpringClient()
    fast_llm = _FakeRouterLlm()
    main_llm = _ScriptedToolLlm([
        AIMessage(content="", tool_calls=[{"id": "c1", "name": "get_revenue_report", "args": {}}]),
        AIMessage(content="Doanh thu 250 triệu."),
        AIMessage(content="Chi tiết Team A là 150 triệu."),
    ])
    graph = build_chat_graph(main_llm=main_llm, fast_llm=fast_llm, spring_client=spring)
    config = {"configurable": {"thread_id": "user:7", "actor": _admin_actor()}}

    asyncio.run(graph.ainvoke({"messages": [HumanMessage(content="Xem doanh thu")], "role": "ADMIN"}, config))
    asyncio.run(graph.ainvoke({"messages": [HumanMessage(content="Team A bao nhiêu?")], "role": "ADMIN"}, config))

    turn2_router_msgs = fast_llm.calls[1]
    assert all(not isinstance(m, ToolMessage) for m in turn2_router_msgs)
    assert [m.content for m in turn2_router_msgs[1:]] == [
        "Xem doanh thu",
        "Doanh thu 250 triệu.",
        "Team A bao nhiêu?",
    ]


def test_tool_error_returns_graceful_tool_message():
    spring = _FakeSpringClient(raise_error=SpringApiError(500, "Backend down"))
    fast_llm = _FakeRouterLlm()
    main_llm = _ScriptedToolLlm([
        AIMessage(content="", tool_calls=[{"id": "c1", "name": "get_revenue_report", "args": {}}]),
        AIMessage(content="Hiện backend doanh thu đang gặp lỗi."),
    ])
    graph = build_chat_graph(main_llm=main_llm, fast_llm=fast_llm, spring_client=spring)

    result = asyncio.run(
        graph.ainvoke(
            {"messages": [HumanMessage(content="Xem doanh thu")], "role": "ADMIN"},
            config={"configurable": {"thread_id": "user:7", "actor": _admin_actor()}},
        )
    )
    tool_msgs = [m for m in result["messages"] if isinstance(m, ToolMessage)]
    assert len(tool_msgs) == 1
    assert "Backend down" in tool_msgs[0].content


def test_chat_endpoint_handles_graph_recursion_error():
    spring = _FakeSpringClient()
    fast_llm = _FakeRouterLlm()
    infinite_tool_call = AIMessage(
        content="",
        tool_calls=[{"id": "loop_1", "name": "get_current_payroll_status", "args": {}}],
    )
    main_llm = _ScriptedToolLlm([infinite_tool_call])
    graph = build_chat_graph(main_llm=main_llm, fast_llm=fast_llm, spring_client=spring)

    app.dependency_overrides[get_current_actor] = _admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph
    try:
        with TestClient(app) as client:
            response = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-loop", "message": "Kiểm tra lương"},
            )
        assert response.status_code == 200
        assert "quá nhiều bước" in response.json()["message"]
        assert response.json()["used_tools"] == []
    finally:
        app.dependency_overrides.clear()


def test_pair_exercise_get_schedule_overview():
    spring = _FakeSpringClient()
    tool_obj = ToolRegistry(spring).get_tool_map("ADMIN")["get_schedule_overview"]
    config = {"configurable": {"actor": _admin_actor()}}

    # 1. Sai định dạng ngày -> không gọi Spring, trả thông báo lỗi thân thiện
    bad_fmt = asyncio.run(tool_obj.ainvoke({"week_start": "abc"}, config=config))
    assert isinstance(bad_fmt, str)
    assert len(spring.calls) == 0

    # 2. Không phải thứ Hai (2026-12-08 là thứ Ba) -> không gọi Spring, nhắc dùng thứ Hai
    not_monday = asyncio.run(tool_obj.ainvoke({"week_start": "2026-12-08"}, config=config))
    assert "thứ Hai" in not_monday
    assert len(spring.calls) == 0

    # 3. Đúng thứ Hai (2026-12-07) -> gọi đúng endpoint + weekStart, sạch noise
    ok = asyncio.run(tool_obj.ainvoke({"week_start": "2026-12-07"}, config=config))
    assert spring.calls == [("/service/schedules/teams-overview", 7, {"weekStart": "2026-12-07"})]
    parsed = json.loads(ok)
    assert parsed["weekStart"] == "2026-12-07"
    assert "avatarUrl" not in ok
