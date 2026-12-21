import asyncio

from fastapi.testclient import TestClient
import httpx
from langchain_core.messages import AIMessage, BaseMessage, HumanMessage, SystemMessage

from app.agent.router import RouteDecision, classify_intent
from app.auth.dependencies import get_current_actor
from app.auth.schemas import ActorContext
from app.dependencies import get_fast_llm, get_resources
from app.lifespan import AppResources
from app.main import app


class _FakeStructuredRunnable:
    def __init__(self, decision: RouteDecision):
        self._decision = decision
        self.captured_messages: list[BaseMessage] = []

    async def ainvoke(self, messages: list[BaseMessage]) -> RouteDecision:
        self.captured_messages = list(messages)
        return self._decision


class _FakeLlm:
    def __init__(self, decision: RouteDecision):
        self.runnable = _FakeStructuredRunnable(decision)
        self.captured_schema = None

    def with_structured_output(self, schema):
        self.captured_schema = schema
        return self.runnable


def _fake_actor() -> ActorContext:
    return ActorContext(user_id=7, username="admin_a", role="ADMIN", auth_version=1)


def test_classify_intent_includes_system_recent_and_user_messages():
    fake_llm = _FakeLlm(RouteDecision(route="operational", reason="Tiếp nối hội thoại đăng ký lịch."))
    recent = [
        HumanMessage(content="mở lịch tuần sau"),
        AIMessage(content="Bạn muốn đăng ký ca sáng hay ca chiều?"),
        HumanMessage(content="cho mình hỏi thêm"),
        AIMessage(content="Bạn chọn ca nào?"),
        HumanMessage(content="đợi chút"),
    ]

    result = asyncio.run(classify_intent(fake_llm, "ca sáng thứ 5 nhé", recent_messages=recent))

    assert result == RouteDecision(route="operational", reason="Tiếp nối hội thoại đăng ký lịch.")
    assert fake_llm.captured_schema is RouteDecision
    captured = fake_llm.runnable.captured_messages
    # Chỉ lấy SystemMessage + tối đa 4 tin gần nhất + HumanMessage hiện tại = 6 tin
    assert len(captured) == 6
    assert isinstance(captured[0], SystemMessage)
    assert [m.content for m in captured[1:5]] == [
        "Bạn muốn đăng ký ca sáng hay ca chiều?",
        "cho mình hỏi thêm",
        "Bạn chọn ca nào?",
        "đợi chút",
    ]
    assert isinstance(captured[5], HumanMessage)
    assert captured[5].content == "ca sáng thứ 5 nhé"


def test_classify_returns_503_when_llm_not_configured():
    app.dependency_overrides[get_current_actor] = _fake_actor
    app.dependency_overrides[get_resources] = lambda: AppResources(http=httpx.AsyncClient(), llm=None)
    try:
        with TestClient(app) as client:
            response = client.post("/internal/v1/classify", json={"message": "xem doanh thu"})
        assert response.status_code == 503
        assert "GEMINI_API_KEY" in response.json()["detail"]
    finally:
        app.dependency_overrides.clear()


def test_classify_rejects_blank_message_with_422():
    fake_llm = _FakeLlm(RouteDecision(route="operational", reason="ok"))
    app.dependency_overrides[get_current_actor] = _fake_actor
    app.dependency_overrides[get_fast_llm] = lambda: fake_llm
    try:
        with TestClient(app) as client:
            response = client.post("/internal/v1/classify", json={"message": "   "})
        assert response.status_code == 422
    finally:
        app.dependency_overrides.clear()


def test_classify_returns_route_decision_with_mocked_llm():
    expected = RouteDecision(route="operational", reason="Yêu cầu xem doanh thu hệ thống.")
    fake_llm = _FakeLlm(expected)
    app.dependency_overrides[get_current_actor] = _fake_actor
    app.dependency_overrides[get_fast_llm] = lambda: fake_llm
    try:
        with TestClient(app) as client:
            response = client.post(
                "/internal/v1/classify",
                json={"message": "  xem doanh thu tháng này  "},
            )
        assert response.status_code == 200
        assert response.json() == {"route": "operational", "reason": "Yêu cầu xem doanh thu hệ thống."}
        assert fake_llm.runnable.captured_messages[-1].content == "xem doanh thu tháng này"
    finally:
        app.dependency_overrides.clear()
