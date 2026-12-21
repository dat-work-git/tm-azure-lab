from typing import Any

from fastapi.testclient import TestClient
from langchain_core.messages import AIMessage

from app.agent.graph import build_chat_graph
from app.auth.dependencies import get_current_actor
from app.auth.schemas import ActorContext
from app.dependencies import get_chat_graph
from app.main import app
from tests.hitl_test_doubles import FakeRouterLlm, ScriptedToolLlm, admin_actor


class _FakeContractSpringClient:
    def __init__(self, *, contracts: list[dict[str, Any]] | None = None):
        self.get_calls: list[tuple[str, int, dict[str, Any] | None]] = []
        self.patch_calls: list[tuple[str, int, dict[str, Any]]] = []
        self._contracts = contracts if contracts is not None else [
            {
                "id": 201,
                "ownerUserId": 15,
                "teamId": 1,
                "ownerDisplayName": "Nguyễn Văn Minh",
                "teamName": "Team Alpha",
                "address": "123 Lê Lợi, Q1",
                "closedDate": "2026-12-05",
                "commissionCollected": False,
                "note": "Khách hẹn T5",
                "status": "ACTIVE",
                "version": 2,
            },
            {
                "id": 202,
                "ownerUserId": 16,
                "teamId": 1,
                "ownerDisplayName": "Lê Thị Hoa",
                "teamName": "Team Alpha",
                "address": "456 Nguyễn Huệ, Q1",
                "closedDate": "2026-12-06",
                "commissionCollected": False,
                "note": None,
                "status": "ACTIVE",
                "version": 4,
            },
        ]

    async def get(
        self,
        path: str,
        actor: ActorContext,
        params: dict[str, Any] | None = None,
    ) -> Any:
        self.get_calls.append((path, actor.user_id, params))
        if path.startswith("/service/contracts/"):
            target_id = int(path.rsplit("/", 1)[-1])
            for contract in self._contracts:
                if contract["id"] == target_id:
                    return dict(contract)
            return {}
        if path == "/service/contracts":
            params = params or {}
            status_filter = str(params.get("status") or "").upper()
            kw = str(params.get("keyword") or "").strip().lower()
            matched = [
                dict(c)
                for c in self._contracts
                if (not status_filter or str(c.get("status", "")).upper() == status_filter)
                and (
                    not kw
                    or kw in str(c.get("address") or "").lower()
                    or kw in str(c.get("ownerDisplayName") or "").lower()
                )
            ]
            return {"content": matched}
        return {}

    async def patch(
        self,
        path: str,
        actor: ActorContext,
        json_body: dict[str, Any],
    ) -> Any:
        self.patch_calls.append((path, actor.user_id, json_body))
        parts = path.strip("/").split("/")
        target_id = int(parts[2])
        base = next((dict(c) for c in self._contracts if c["id"] == target_id), {"id": target_id, "version": 1})
        base["version"] = int(json_body.get("expectedVersion", base.get("version", 1))) + 1
        if path.endswith("/commission-collection"):
            base["commissionCollected"] = json_body["collected"]
        elif path.endswith("/note"):
            base["note"] = json_body["note"]
        return base


def test_hitl_contract_commission_collected_approve_and_reject():
    # Pha 1: Tìm theo keyword duy nhất -> dừng xác nhận -> APPROVE -> PATCH 1 lần
    spring_approve = _FakeContractSpringClient()
    approve_llm = ScriptedToolLlm([
        AIMessage(
            content="",
            tool_calls=[
                {
                    "id": "call_comm_1",
                    "name": "update_contract_commission_collected",
                    "args": {"collected": True, "keyword": "Lê Lợi"},
                }
            ],
        ),
        AIMessage(content="Đã đánh dấu đã thu hoa hồng cho hợp đồng #201."),
    ])
    graph_approve = build_chat_graph(
        main_llm=approve_llm,
        fast_llm=FakeRouterLlm(),
        spring_client=spring_approve,
    )

    app.dependency_overrides[get_current_actor] = admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph_approve
    try:
        with TestClient(app) as client:
            res1 = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-c1", "message": "Đánh dấu đã thu hoa hồng hợp đồng Lê Lợi"},
            )
            assert res1.status_code == 200
            body1 = res1.json()
            assert body1["status"] == "REQUIRES_CONFIRMATION"
            assert body1["input_locked"] is True
            assert body1["pending_action"]["action_type"] == "UPDATE_CONTRACT_COMMISSION_COLLECTED"
            assert body1["pending_action"]["details"]["contract_id"] == 201
            assert body1["pending_action"]["details"]["expected_version"] == 2
            assert spring_approve.patch_calls == []
            assert spring_approve.get_calls == [
                (
                    "/service/contracts",
                    7,
                    {"status": "ACTIVE", "keyword": "Lê Lợi", "page": 0, "size": 10},
                )
            ]

            res2 = client.post(
                "/internal/v1/chat/resume",
                json={
                    "request_id": "req-c2",
                    "interrupt_id": body1["pending_action"]["interrupt_id"],
                    "decision": "APPROVE",
                },
            )
            assert res2.status_code == 200
            body2 = res2.json()
            assert body2["status"] == "APPLIED"
            assert body2["input_locked"] is False
            assert spring_approve.patch_calls == [
                ("/service/contracts/201/commission-collection", 7, {"collected": True, "expectedVersion": 2})
            ]
    finally:
        app.dependency_overrides.clear()

    # Pha 2: Tra cứu trực tiếp contract_id -> REJECT -> không gọi PATCH
    spring_reject = _FakeContractSpringClient()
    reject_llm = ScriptedToolLlm([
        AIMessage(
            content="",
            tool_calls=[
                {
                    "id": "call_comm_2",
                    "name": "update_contract_commission_collected",
                    "args": {"collected": True, "contract_id": 202},
                }
            ],
        ),
        AIMessage(content="Đã hủy thao tác đánh dấu thu hoa hồng."),
    ])
    graph_reject = build_chat_graph(
        main_llm=reject_llm,
        fast_llm=FakeRouterLlm(),
        spring_client=spring_reject,
    )

    app.dependency_overrides[get_current_actor] = admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph_reject
    try:
        with TestClient(app) as client:
            res3 = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-c3", "message": "Đánh dấu thu hoa hồng hợp đồng 202"},
            )
            assert res3.status_code == 200
            body3 = res3.json()
            assert body3["status"] == "REQUIRES_CONFIRMATION"
            assert body3["pending_action"]["details"]["contract_id"] == 202

            res4 = client.post(
                "/internal/v1/chat/resume",
                json={
                    "request_id": "req-c4",
                    "interrupt_id": body3["pending_action"]["interrupt_id"],
                    "decision": "REJECT",
                },
            )
            assert res4.status_code == 200
            body4 = res4.json()
            assert body4["status"] == "REJECTED"
            assert body4["input_locked"] is False
            assert spring_reject.patch_calls == []
    finally:
        app.dependency_overrides.clear()


def test_hitl_contract_note_validation_ambiguity_and_approve():
    # Kiểm tra trùng keyword & vượt quá 500 ký tự đều trả lỗi/gợi ý trước interrupt, không PATCH
    spring_guard = _FakeContractSpringClient()
    guard_llm = ScriptedToolLlm([
        AIMessage(
            content="",
            tool_calls=[
                {
                    "id": "call_note_over",
                    "name": "update_contract_note",
                    "args": {"note": "x" * 501, "contract_id": 202},
                }
            ],
        ),
        AIMessage(
            content="",
            tool_calls=[
                {
                    "id": "call_note_ambig",
                    "name": "update_contract_note",
                    "args": {"note": "Ghi chú mới", "keyword": "Q1"},
                }
            ],
        ),
        AIMessage(content="Tìm thấy 2 hợp đồng ở Q1 (#201, #202), vui lòng chọn rõ ID."),
    ])
    graph_guard = build_chat_graph(
        main_llm=guard_llm,
        fast_llm=FakeRouterLlm(),
        spring_client=spring_guard,
    )

    app.dependency_overrides[get_current_actor] = admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph_guard
    try:
        with TestClient(app) as client:
            res_guard = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-n0", "message": "Cập nhật ghi chú hợp đồng Q1"},
            )
            assert res_guard.status_code == 200
            body_guard = res_guard.json()
            assert body_guard["status"] == "COMPLETED"
            assert body_guard["input_locked"] is False
            assert spring_guard.patch_calls == []
    finally:
        app.dependency_overrides.clear()

    # Hợp lệ -> interrupt -> APPROVE -> PATCH /service/contracts/202/note
    spring_ok = _FakeContractSpringClient()
    ok_llm = ScriptedToolLlm([
        AIMessage(
            content="",
            tool_calls=[
                {
                    "id": "call_note_ok",
                    "name": "update_contract_note",
                    "args": {"note": "Đã nhận đủ hồ sơ gốc", "contract_id": 202},
                }
            ],
        ),
        AIMessage(content="Đã cập nhật ghi chú cho hợp đồng #202."),
    ])
    graph_ok = build_chat_graph(
        main_llm=ok_llm,
        fast_llm=FakeRouterLlm(),
        spring_client=spring_ok,
    )

    app.dependency_overrides[get_current_actor] = admin_actor
    app.dependency_overrides[get_chat_graph] = lambda: graph_ok
    try:
        with TestClient(app) as client:
            res1 = client.post(
                "/internal/v1/chat",
                json={"request_id": "req-n1", "message": "Cập nhật ghi chú hợp đồng #202"},
            )
            assert res1.status_code == 200
            body1 = res1.json()
            assert body1["status"] == "REQUIRES_CONFIRMATION"
            assert body1["pending_action"]["action_type"] == "UPDATE_CONTRACT_NOTE"
            assert body1["pending_action"]["details"]["new_note"] == "Đã nhận đủ hồ sơ gốc"
            assert spring_ok.patch_calls == []

            res2 = client.post(
                "/internal/v1/chat/resume",
                json={
                    "request_id": "req-n2",
                    "interrupt_id": body1["pending_action"]["interrupt_id"],
                    "decision": "APPROVE",
                },
            )
            assert res2.status_code == 200
            body2 = res2.json()
            assert body2["status"] == "APPLIED"
            assert spring_ok.patch_calls == [
                (
                    "/service/contracts/202/note",
                    7,
                    {"note": "Đã nhận đủ hồ sơ gốc", "expectedVersion": 4},
                )
            ]
    finally:
        app.dependency_overrides.clear()
