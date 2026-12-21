import asyncio

from fastapi.testclient import TestClient
import httpx
from langchain_core.messages import AIMessage, BaseMessage, HumanMessage, SystemMessage

from app.agent.graph import build_chat_graph
from app.agent.prompts import OUT_OF_SCOPE_REPLY, get_agent_system_prompt
from app.agent.router import RouteDecision
from app.auth.dependencies import get_current_actor
from app.auth.schemas import ActorContext
from app.dependencies import get_chat_graph, get_resources
from app.lifespan import AppResources
from app.main import app


class _FakeRouterRunnable:
    def __init__(self, router_llm):
        self._router_llm = router_llm

    async def ainvoke(self, messages: list[BaseMessage]) -> RouteDecision:
        self._router_llm.calls.append(list(messages))
        latest = str(messages[-1].content)
        if "thơ" in latest or "bỏ qua" in latest:
            return RouteDecision(route="out_of_scope", reason="Ngoài phạm vi hệ thống.")
        return RouteDecision(route="operational", reason="Thuộc phạm vi hệ thống.")


class _FakeRouterLlm:
    def __init__(self):
        self.calls: list[list[BaseMessage]] = []

    def with_structured_output(self, schema):
        return _FakeRouterRunnable(self)


class _FakeMainLlm:
    def __init__(self):
        self.calls: list[list[BaseMessage]] = []

    async def ainvoke(self, messages: list[BaseMessage]) -> AIMessage:
        self.calls.append(list(messages))
        return AIMessage(content=f"Trả lời lượt {len(self.calls)}")


def _fake_actor() -> ActorContext:
    return ActorContext(user_id=7, username="admin_a", role="ADMIN", auth_version=1)


def test_out_of_scope_goes_to_decline_and_never_calls_main_llm():
    fast_llm = _FakeRouterLlm()
    main_llm = _FakeMainLlm()
    graph = build_chat_graph(main_llm=main_llm, fast_llm=fast_llm)

    result = asyncio.run(
        graph.ainvoke(
            {"messages": [HumanMessage(content="Viết bài thơ con mèo")], "role": "ADMIN"},
            config={"configurable": {"thread_id": "user:7"}},
        )
    )

    assert result["route"] == "out_of_scope"
    assert result["messages"][-1].content == OUT_OF_SCOPE_REPLY
    assert len(main_llm.calls) == 0


def test_multi_turn_memory_keeps_history_and_static_system_prompt():
    fast_llm = _FakeRouterLlm()
    main_llm = _FakeMainLlm()
    graph = build_chat_graph(main_llm=main_llm, fast_llm=fast_llm)
    config = {"configurable": {"thread_id": "user:7"}}

    asyncio.run(graph.ainvoke({"messages": [HumanMessage(content="Chào bạn, mình tên Minh")], "role": "ADMIN"}, config))
    asyncio.run(graph.ainvoke({"messages": [HumanMessage(content="Tên mình là gì?")], "role": "ADMIN"}, config))

    assert len(main_llm.calls) == 2
    turn1_msgs = main_llm.calls[0]
    turn2_msgs = main_llm.calls[1]

    # SystemMessage ở vị trí 0 giữ nguyên y hệt giữa các lượt để ăn Prompt Cache
    assert isinstance(turn1_msgs[0], SystemMessage)
    assert turn1_msgs[0].content == get_agent_system_prompt("ADMIN")
    assert turn2_msgs[0].content == turn1_msgs[0].content

    # Lượt 2 nhận đủ lịch sử: [System, Human(L1), AI(L1), Human(L2)]
    assert len(turn2_msgs) == 4
    assert [m.content for m in turn2_msgs[1:]] == [
        "Chào bạn, mình tên Minh",
        "Trả lời lượt 1",
        "Tên mình là gì?",
    ]


def test_different_users_have_isolated_threads():
    fast_llm = _FakeRouterLlm()
    main_llm = _FakeMainLlm()
    graph = build_chat_graph(main_llm=main_llm, fast_llm=fast_llm)

    asyncio.run(
        graph.ainvoke(
            {"messages": [HumanMessage(content="Bí mật của user 7")], "role": "ADMIN"},
            config={"configurable": {"thread_id": "user:7"}},
        )
    )
    asyncio.run(
        graph.ainvoke(
            {"messages": [HumanMessage(content="Xin chào, mình là user 8")], "role": "USER"},
            config={"configurable": {"thread_id": "user:8"}},
        )
    )

    user8_msgs = main_llm.calls[1]
    assert len(user8_msgs) == 2
    assert user8_msgs[0].content == get_agent_system_prompt("USER")
    assert user8_msgs[1].content == "Xin chào, mình là user 8"


def test_chat_endpoint_returns_503_when_graph_not_configured():
    app.dependency_overrides[get_current_actor] = _fake_actor
    app.dependency_overrides[get_resources] = lambda: AppResources(http=httpx.AsyncClient(), chat_graph=None)
    try:
        with TestClient(app) as client:
            response = client.post("/internal/v1/chat", json={"request_id": "req-1", "message": "xem doanh thu"})
        assert response.status_code == 503
    finally:
        app.dependency_overrides.clear()


def test_chat_endpoint_returns_completed_response():
    graph = build_chat_graph(main_llm=_FakeMainLlm(), fast_llm=_FakeRouterLlm())
    app.dependency_overrides[get_current_actor] = _fake_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph
    try:
        with TestClient(app) as client:
            response = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-1", "message": "  xem doanh thu  "},
            )
        assert response.status_code == 200
        assert response.json() == {
            "request_id": "req-1",
            "thread_id": "user:7",
            "route": "operational",
            "status": "COMPLETED",
            "message": "Trả lời lượt 1",
            "used_tools": [],
            "input_locked": False,
            "pending_action": None,
        }
    finally:
        app.dependency_overrides.clear()
