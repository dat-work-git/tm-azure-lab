from typing import Any, Literal

from fastapi import APIRouter, HTTPException, status
from langchain_core.messages import BaseMessage, HumanMessage, ToolMessage
from langgraph.errors import GraphRecursionError
from langgraph.types import Command
from pydantic import BaseModel, Field, field_validator

from app.agent.graph import extract_message_text
from app.agent.router import RouteType
from app.auth.dependencies import CurrentActorDep
from app.dependencies import ChatGraphDep

router = APIRouter(prefix="/internal/v1", tags=["internal-chat"])


class ChatRequest(BaseModel):
    request_id: str = Field(min_length=1, max_length=100)
    message: str = Field(min_length=1, max_length=1000)

    @field_validator("message")
    @classmethod
    def must_not_be_blank(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Tin nhắn không được để trống")
        return cleaned


class ResumeChatRequest(BaseModel):
    request_id: str = Field(min_length=1, max_length=100)
    interrupt_id: str = Field(min_length=1, max_length=100)
    decision: Literal["APPROVE", "REJECT"]


class ChatResponse(BaseModel):
    request_id: str
    thread_id: str
    route: RouteType
    status: Literal["COMPLETED", "OUT_OF_SCOPE", "REQUIRES_CONFIRMATION", "APPLIED", "REJECTED"]
    message: str
    used_tools: list[str] = Field(default_factory=list)
    input_locked: bool = False
    pending_action: dict[str, Any] | None = None


def _extract_turn_used_tools(messages: list[BaseMessage]) -> list[str]:
    """Lấy danh sách tên tool đã gọi tính từ tin nhắn Human cuối cùng của lượt hiện tại."""
    last_human_idx = -1
    for idx in range(len(messages) - 1, -1, -1):
        if isinstance(messages[idx], HumanMessage):
            last_human_idx = idx
            break
    names = [
        msg.name
        for msg in messages[last_human_idx + 1 :]
        if isinstance(msg, ToolMessage) and msg.name
    ]
    return list(dict.fromkeys(names))


def _extract_pending_action(result: dict[str, Any]) -> dict[str, Any] | None:
    interrupts = result.get("__interrupt__")
    if not interrupts:
        return None
    first = interrupts[0]
    intr_id = getattr(first, "id", None)
    val = getattr(first, "value", first)
    if isinstance(val, dict):
        return {"interrupt_id": intr_id, **val}
    return {"interrupt_id": intr_id, "summary": str(val)}


async def _get_pending_interrupt_state(
    graph: Any,
    config: dict[str, Any],
) -> tuple[bool, set[str]]:
    if not hasattr(graph, "aget_state"):
        return False, set()
    snapshot = await graph.aget_state(config)
    interrupt_objs = list(getattr(snapshot, "interrupts", None) or ())
    for task in getattr(snapshot, "tasks", None) or ():
        interrupt_objs.extend(getattr(task, "interrupts", None) or ())
    ids = {str(intr.id) for intr in interrupt_objs if getattr(intr, "id", None)}
    return bool(interrupt_objs), ids


def _build_recursion_fallback(request_id: str, thread_id: str) -> ChatResponse:
    return ChatResponse(
        request_id=request_id,
        thread_id=thread_id,
        route="operational",
        status="COMPLETED",
        message="Yêu cầu cần quá nhiều bước tra cứu liên tiếp. Bạn vui lòng hỏi cụ thể hơn nhé.",
        used_tools=[],
    )


@router.post("/chat")
async def chat(
    body: ChatRequest,
    actor: CurrentActorDep,
    graph: ChatGraphDep,
) -> ChatResponse:
    # Truyền actor qua `configurable` để Tool ký JWT ai:read/ai:write mà không lưu thừa auth vào Checkpointer
    config = {
        "configurable": {"thread_id": actor.thread_id, "actor": actor},
        "recursion_limit": 8,
    }
    has_pending, _ = await _get_pending_interrupt_state(graph, config)
    if has_pending:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Đang có thao tác chờ xác nhận (Do it / Not this). Vui lòng xác nhận trước khi nhắn tiếp.",
        )

    try:
        result = await graph.ainvoke(
            {"messages": [HumanMessage(content=body.message)], "role": actor.role},
            config=config,
        )
    except GraphRecursionError:
        return _build_recursion_fallback(body.request_id, actor.thread_id)

    pending = _extract_pending_action(result)
    route: RouteType = result.get("route", "operational")
    if pending is not None:
        return ChatResponse(
            request_id=body.request_id,
            thread_id=actor.thread_id,
            route=route,
            status="REQUIRES_CONFIRMATION",
            message=str(pending.get("summary", "Vui lòng xác nhận thao tác.")),
            used_tools=_extract_turn_used_tools(result["messages"]),
            input_locked=True,
            pending_action=pending,
        )

    reply_text = extract_message_text(result["messages"][-1].content)
    chat_status: Literal["COMPLETED", "OUT_OF_SCOPE"] = (
        "OUT_OF_SCOPE" if route == "out_of_scope" else "COMPLETED"
    )
    return ChatResponse(
        request_id=body.request_id,
        thread_id=actor.thread_id,
        route=route,
        status=chat_status,
        message=reply_text,
        used_tools=_extract_turn_used_tools(result["messages"]),
    )


@router.post("/chat/resume")
async def resume_chat(
    body: ResumeChatRequest,
    actor: CurrentActorDep,
    graph: ChatGraphDep,
) -> ChatResponse:
    config = {
        "configurable": {"thread_id": actor.thread_id, "actor": actor},
        "recursion_limit": 8,
    }
    has_pending, pending_ids = await _get_pending_interrupt_state(graph, config)
    if not has_pending:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Không có thao tác nào đang chờ xác nhận.",
        )
    if body.interrupt_id not in pending_ids:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="interrupt_id không khớp với thao tác đang chờ xác nhận.",
        )

    try:
        # Map đích danh theo interrupt_id để không sinh dòng NULL_TASK_ID (0000...) và chống bấm nhầm Card cũ
        result = await graph.ainvoke(
            Command(resume={body.interrupt_id: {"decision": body.decision}}),
            config=config,
        )
    except GraphRecursionError:
        return _build_recursion_fallback(body.request_id, actor.thread_id)

    pending = _extract_pending_action(result)
    route: RouteType = result.get("route", "operational")
    if pending is not None:
        return ChatResponse(
            request_id=body.request_id,
            thread_id=actor.thread_id,
            route=route,
            status="REQUIRES_CONFIRMATION",
            message=str(pending.get("summary", "Vui lòng xác nhận thao tác.")),
            used_tools=_extract_turn_used_tools(result["messages"]),
            input_locked=True,
            pending_action=pending,
        )

    reply_text = extract_message_text(result["messages"][-1].content)
    final_status: Literal["APPLIED", "REJECTED"] = (
        "APPLIED" if body.decision == "APPROVE" else "REJECTED"
    )
    return ChatResponse(
        request_id=body.request_id,
        thread_id=actor.thread_id,
        route=route,
        status=final_status,
        message=reply_text,
        used_tools=_extract_turn_used_tools(result["messages"]),
        input_locked=False,
        pending_action=None,
    )
