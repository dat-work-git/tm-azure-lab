import asyncio
import json
from typing import Any

from fastapi.testclient import TestClient
import httpx
import jwt
from langchain_core.messages import AIMessage, HumanMessage

from app.agent.graph import build_chat_graph
from app.agent.tools.registry import ToolRegistry
from app.auth.dependencies import INTERNAL_TOKEN_HEADER, get_current_actor
from app.auth.schemas import ActorContext
from app.clients.spring_client import SpringApiClient
from app.config import Settings
from app.dependencies import get_chat_graph
from app.main import app
from tests.hitl_test_doubles import (
    FakeRouterLlm as _FakeRouterLlm,
    ScriptedToolLlm as _ScriptedToolLlm,
    admin_actor as _admin_actor,
)


class _FakeHitlSpringClient:
    def __init__(self, *, schedules: list[dict[str, Any]] | None = None):
        self.get_calls: list[tuple[str, int, dict[str, Any] | None]] = []
        self.patch_calls: list[tuple[str, int, dict[str, Any]]] = []
        self._schedules = schedules if schedules is not None else [
            {
                "id": 100,
                "userId": 15,
                "userFullName": "Nguyễn Văn Minh",
                "teamId": 1,
                "weekStart": "2026-12-07",
                "version": 3,
                "entries": [
                    {
                        "id": 42,
                        "shiftDefinitionId": 1,
                        "workDate": "2026-12-10",
                        "note": "Ca sáng",
                        "off": False,
                    }
                ],
            }
        ]

    async def get(
        self,
        path: str,
        actor: ActorContext,
        params: dict[str, Any] | None = None,
    ) -> Any:
        self.get_calls.append((path, actor.user_id, params))
        if path == "/service/schedules/management":
            return self._schedules
        return {}

    async def patch(
        self,
        path: str,
        actor: ActorContext,
        json_body: dict[str, Any],
    ) -> Any:
        self.patch_calls.append((path, actor.user_id, json_body))
        return {
            "id": 100,
            "userId": 15,
            "userFullName": "Nguyễn Văn Minh",
            "version": 4,
            "entries": [
                {
                    "id": 42,
                    "shiftDefinitionId": 1,
                    "workDate": "2026-12-10",
                    "off": json_body["off"],
                }
            ],
        }


def test_hitl_pause_409_lock_and_approve_calls_patch_once():
    spring = _FakeHitlSpringClient()
    main_llm = _ScriptedToolLlm([
        AIMessage(
            content="",
            tool_calls=[
                {
                    "id": "call_write_1",
                    "name": "mark_schedule_entry_off",
                    "args": {"employee_name": "Minh", "work_date": "2026-12-10", "off": True},
                }
            ],
        ),
        AIMessage(content="Đã đánh dấu OFF cho Nguyễn Văn Minh ngày 2026-12-10."),
    ])
    graph = build_chat_graph(main_llm=main_llm, fast_llm=_FakeRouterLlm(), spring_client=spring)

    app.dependency_overrides[get_current_actor] = _admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph
    try:
        with TestClient(app) as client:
            # 1. Yêu cầu thao tác ghi -> đóng băng ở interrupt(), TUYỆT ĐỐI chưa gọi PATCH
            res1 = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-1", "message": "Đánh dấu off cho Minh ngày 2026-12-10"},
            )
            assert res1.status_code == 200
            body1 = res1.json()
            assert body1["status"] == "REQUIRES_CONFIRMATION"
            assert body1["input_locked"] is True
            intr_id = body1["pending_action"]["interrupt_id"]
            assert intr_id
            assert body1["pending_action"]["details"]["entry_id"] == 42
            assert body1["pending_action"]["details"]["expected_version"] == 3
            assert spring.patch_calls == []
            assert spring.get_calls == [
                ("/service/schedules/management", 7, {"weekStart": "2026-12-07"})
            ]

            # 2. Cố nhắn tiếp khi đang khóa ô chat -> HTTP 409 Conflict
            blocked = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-2", "message": "Hỏi câu khác"},
            )
            assert blocked.status_code == 409
            assert spring.patch_calls == []

            # 2b. Gửi sai interrupt_id -> HTTP 409 Conflict
            wrong_id_res = client.post(
                "/internal/v1/chat/resume",
                json={"request_id": "req-2b", "interrupt_id": "wrong-id", "decision": "APPROVE"},
            )
            assert wrong_id_res.status_code == 409
            assert spring.patch_calls == []

            # 3. Admin bấm APPROVE đúng interrupt_id -> rã đông chạy PATCH đúng 1 lần kèm expectedVersion=3
            res2 = client.post(
                "/internal/v1/chat/resume",
                json={"request_id": "req-3", "interrupt_id": intr_id, "decision": "APPROVE"},
            )
            assert res2.status_code == 200
            body2 = res2.json()
            assert body2["status"] == "APPLIED"
            assert body2["input_locked"] is False
            assert body2["pending_action"] is None
            assert body2["used_tools"] == ["mark_schedule_entry_off"]
            assert "Nguyễn Văn Minh" in body2["message"]
            assert spring.patch_calls == [
                ("/service/schedules/entries/42/off", 7, {"off": True, "expectedVersion": 3})
            ]

            # 4. Bấm resume lần 2 khi không còn pending -> HTTP 409 Conflict
            res_dup = client.post(
                "/internal/v1/chat/resume",
                json={"request_id": "req-4", "interrupt_id": intr_id, "decision": "APPROVE"},
            )
            assert res_dup.status_code == 409
            assert len(spring.patch_calls) == 1
    finally:
        app.dependency_overrides.clear()


def test_hitl_reject_never_calls_patch():
    spring = _FakeHitlSpringClient()
    main_llm = _ScriptedToolLlm([
        AIMessage(
            content="",
            tool_calls=[
                {
                    "id": "call_write_1",
                    "name": "mark_schedule_entry_off",
                    "args": {"employee_name": "Minh", "work_date": "2026-12-10", "off": True},
                }
            ],
        ),
        AIMessage(content="Đã hủy yêu cầu đánh dấu OFF theo quyết định của bạn."),
    ])
    graph = build_chat_graph(main_llm=main_llm, fast_llm=_FakeRouterLlm(), spring_client=spring)

    app.dependency_overrides[get_current_actor] = _admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph
    try:
        with TestClient(app) as client:
            res1 = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-r1", "message": "Cho Minh nghỉ 2026-12-10"},
            )
            assert res1.status_code == 200
            body1 = res1.json()
            assert body1["status"] == "REQUIRES_CONFIRMATION"
            intr_id = body1["pending_action"]["interrupt_id"]
            assert spring.patch_calls == []

            res2 = client.post(
                "/internal/v1/chat/resume",
                json={"request_id": "req-r2", "interrupt_id": intr_id, "decision": "REJECT"},
            )
            assert res2.status_code == 200
            body2 = res2.json()
            assert body2["status"] == "REJECTED"
            assert body2["input_locked"] is False
            assert body2["pending_action"] is None
            assert spring.patch_calls == []
    finally:
        app.dependency_overrides.clear()


def test_hitl_ambiguous_employee_or_shift_does_not_interrupt():
    # Case 1: Trùng 2 nhân viên tên Anh
    spring_dup = _FakeHitlSpringClient(
        schedules=[
            {"id": 1, "userId": 10, "userFullName": "Trần Quốc Anh", "version": 1, "entries": []},
            {"id": 2, "userId": 11, "userFullName": "Phạm Đức Anh", "version": 1, "entries": []},
        ]
    )
    tool_dup = ToolRegistry(spring_dup).get_tool_map("ADMIN")["mark_schedule_entry_off"]
    cfg = {"configurable": {"actor": _admin_actor()}}
    msg_dup = asyncio.run(
        tool_dup.ainvoke({"employee_name": "Anh", "work_date": "2026-12-10"}, config=cfg)
    )
    assert "Trần Quốc Anh" in msg_dup and "Phạm Đức Anh" in msg_dup
    assert spring_dup.patch_calls == []

    # Case 2: 1 nhân viên có 2 ca trong cùng ngày
    spring_multi = _FakeHitlSpringClient(
        schedules=[
            {
                "id": 3,
                "userId": 12,
                "userFullName": "Đỗ Văn Hùng",
                "version": 2,
                "entries": [
                    {"id": 71, "shiftDefinitionId": 1, "workDate": "2026-12-10", "off": False},
                    {"id": 72, "shiftDefinitionId": 2, "workDate": "2026-12-10", "off": False},
                ],
            }
        ]
    )
    tool_multi = ToolRegistry(spring_multi).get_tool_map("ADMIN")["mark_schedule_entry_off"]
    msg_multi = asyncio.run(
        tool_multi.ainvoke({"employee_name": "Đỗ Văn Hùng", "work_date": "2026-12-10"}, config=cfg)
    )
    assert "2 ca" in msg_multi
    assert spring_multi.patch_calls == []


def test_spring_client_patch_signs_ai_write_jwt():
    captured_headers: dict[str, str] = {}
    captured_body: dict[str, Any] = {}

    def handler(request: httpx.Request) -> httpx.Response:
        captured_headers[INTERNAL_TOKEN_HEADER] = request.headers[INTERNAL_TOKEN_HEADER]
        captured_body.update(json.loads(request.content.decode("utf-8")))
        return httpx.Response(200, json={"status": 200, "data": {"id": 100, "version": 4}})

    settings = Settings()
    async def _run():
        async with httpx.AsyncClient(
            base_url="http://spring.internal",
            transport=httpx.MockTransport(handler),
        ) as http:
            client = SpringApiClient(http=http, settings=settings)
            return await client.patch(
                "/service/schedules/entries/42/off",
                _admin_actor(),
                {"off": True, "expectedVersion": 3},
            )

    res = asyncio.run(_run())
    assert res == {"id": 100, "version": 4}
    assert captured_body == {"off": True, "expectedVersion": 3}

    claims = jwt.decode(
        captured_headers[INTERNAL_TOKEN_HEADER],
        settings.python_to_java_jwt_secret,
        algorithms=[settings.jwt_algorithm],
        issuer=settings.jwt_issuer_python,
        audience=settings.jwt_issuer_java,
    )
    assert claims["scope"] == "ai:write"
    assert claims["httpMethod"] == "PATCH"
    assert claims["path"] == "/service/schedules/entries/42/off"
    assert "jti" in claims and claims["jti"]


def test_user_role_cannot_invoke_write_tool():
    spring = _FakeHitlSpringClient()
    registry = ToolRegistry(spring)
    assert "mark_schedule_entry_off" in registry.get_tool_map("ADMIN")
    assert registry.is_write_tool("mark_schedule_entry_off") is True
    assert registry.get_tools("USER") == []
    assert registry.get_tools("LEADER") == []


def test_hitl_two_write_tools_in_one_turn_no_double_patch():
    spring = _FakeHitlSpringClient(
        schedules=[
            {
                "id": 100,
                "userId": 15,
                "userFullName": "Nguyễn Văn Minh",
                "teamId": 1,
                "weekStart": "2026-12-07",
                "version": 3,
                "entries": [
                    {"id": 42, "shiftDefinitionId": 1, "workDate": "2026-12-10", "off": False}
                ],
            },
            {
                "id": 101,
                "userId": 16,
                "userFullName": "Lê Thị Hoa",
                "teamId": 1,
                "weekStart": "2026-12-07",
                "version": 5,
                "entries": [
                    {"id": 55, "shiftDefinitionId": 1, "workDate": "2026-12-11", "off": False}
                ],
            },
        ]
    )
    main_llm = _ScriptedToolLlm([
        AIMessage(
            content="",
            tool_calls=[
                {
                    "id": "call_1",
                    "name": "mark_schedule_entry_off",
                    "args": {"employee_name": "Minh", "work_date": "2026-12-10", "off": True},
                },
                {
                    "id": "call_2",
                    "name": "mark_schedule_entry_off",
                    "args": {"employee_name": "Hoa", "work_date": "2026-12-11", "off": True},
                },
            ],
        ),
        AIMessage(content="Đã cập nhật OFF cho cả Nguyễn Văn Minh và Lê Thị Hoa."),
    ])
    graph = build_chat_graph(main_llm=main_llm, fast_llm=_FakeRouterLlm(), spring_client=spring)

    app.dependency_overrides[get_current_actor] = _admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph
    try:
        with TestClient(app) as client:
            # Request 1: Dừng ở Card 1 (Minh), chưa gọi PATCH nào
            res1 = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-m1", "message": "Cho Minh 10/12 và Hoa 11/12 off"},
            )
            assert res1.status_code == 200
            body1 = res1.json()
            assert body1["status"] == "REQUIRES_CONFIRMATION"
            assert body1["input_locked"] is True
            intr_id_1 = body1["pending_action"]["interrupt_id"]
            assert body1["pending_action"]["details"]["entry_id"] == 42
            assert spring.patch_calls == []

            # Request 2: Duyệt Minh -> PATCH Minh 1 lần -> chuyển tiếp sang dừng ở Card 2 (Hoa)
            res2 = client.post(
                "/internal/v1/chat/resume",
                json={"request_id": "req-m2", "interrupt_id": intr_id_1, "decision": "APPROVE"},
            )
            assert res2.status_code == 200
            body2 = res2.json()
            assert body2["status"] == "REQUIRES_CONFIRMATION"
            assert body2["input_locked"] is True
            intr_id_2 = body2["pending_action"]["interrupt_id"]
            assert intr_id_2 != intr_id_1
            assert body2["pending_action"]["details"]["entry_id"] == 55
            assert len(spring.patch_calls) == 1

            # Request 2b: Gửi lại interrupt_id cũ của Card 1 khi đang chờ Card 2 -> HTTP 409 Conflict
            stale = client.post(
                "/internal/v1/chat/resume",
                json={"request_id": "req-m2b", "interrupt_id": intr_id_1, "decision": "APPROVE"},
            )
            assert stale.status_code == 409
            assert len(spring.patch_calls) == 1

            # Request 3: Duyệt Hoa -> Replay qua Minh NHƯNG @task trả cache, KHÔNG Double-PATCH Minh!
            res3 = client.post(
                "/internal/v1/chat/resume",
                json={"request_id": "req-m3", "interrupt_id": intr_id_2, "decision": "APPROVE"},
            )
            assert res3.status_code == 200
            body3 = res3.json()
            assert body3["status"] == "APPLIED"
            assert body3["input_locked"] is False
            assert body3["pending_action"] is None
            assert spring.patch_calls == [
                ("/service/schedules/entries/42/off", 7, {"off": True, "expectedVersion": 3}),
                ("/service/schedules/entries/55/off", 7, {"off": True, "expectedVersion": 5}),
            ]
    finally:
        app.dependency_overrides.clear()
