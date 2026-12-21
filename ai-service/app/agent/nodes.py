import asyncio
from typing import Any

from langchain.messages import ToolCall
from langchain_core.language_models import BaseChatModel
from langchain_core.messages import AIMessage, BaseMessage, HumanMessage, SystemMessage, ToolMessage
from langchain_core.runnables import RunnableConfig
from langchain_core.tools import BaseTool
from langgraph.errors import GraphInterrupt

from app.agent.prompts import OUT_OF_SCOPE_REPLY, get_agent_system_prompt
from app.agent.router import classify_intent
from app.agent.state import AgentState
from app.agent.tools.registry import ToolRegistry
from app.clients.spring_client import SpringApiError


def extract_message_text(content: Any) -> str:
    """Bóc text sạch từ message.content (hỗ trợ cả string lẫn list parts của Gemini 2.5)."""
    if isinstance(content, str):
        return content
    if isinstance(content, list):
        parts: list[str] = []
        for item in content:
            if isinstance(item, str):
                parts.append(item)
            elif isinstance(item, dict) and item.get("type") == "text":
                parts.append(str(item.get("text", "")))
        return "".join(parts)
    return str(content)


def _filter_dialogue_messages(messages: list[BaseMessage]) -> list[BaseMessage]:
    """Lọc bỏ ToolMessage JSON nặng và AIMessage rỗng chữ để flash-lite phân loại nhanh & sạch."""
    dialogue: list[BaseMessage] = []
    for msg in messages:
        if isinstance(msg, HumanMessage):
            dialogue.append(msg)
        elif isinstance(msg, AIMessage) and extract_message_text(msg.content).strip():
            dialogue.append(AIMessage(content=extract_message_text(msg.content)))
    return dialogue


async def _execute_tool_call(
    tool_map: dict[str, BaseTool],
    tc: ToolCall,
    config: RunnableConfig,
) -> ToolMessage:
    tool_name = tc["name"]
    tool_call_id = tc["id"]
    tool_obj = tool_map.get(tool_name)
    if tool_obj is None:
        return ToolMessage(
            content="Tool không tồn tại hoặc không có quyền truy cập.",
            tool_call_id=tool_call_id,
            name=tool_name,
        )
    try:
        output = await tool_obj.ainvoke(tc["args"], config=config)
        return ToolMessage(content=str(output), tool_call_id=tool_call_id, name=tool_name)
    except GraphInterrupt:
        # Bắt buộc ném tiếp để LangGraph đóng băng Checkpointer tại HITL interrupt()
        raise
    except (SpringApiError, Exception) as exc:
        # Trả lỗi về cho LLM dưới dạng ToolMessage để AI tự giải thích thay vì crash 500
        return ToolMessage(
            content=f"Lỗi khi gọi tool {tool_name}: {exc}",
            tool_call_id=tool_call_id,
            name=tool_name,
        )


# Tương đương @Component class ChatNodes bên Java OOP, giữ các dependency bằng self
class ChatNodes:
    def __init__(
        self,
        main_llm: BaseChatModel,
        fast_llm: BaseChatModel,
        tool_registry: ToolRegistry,
    ):
        self.main_llm = main_llm
        self.fast_llm = fast_llm
        self.tool_registry = tool_registry

    async def router_node(self, state: AgentState) -> dict[str, Any]:
        latest = extract_message_text(state["messages"][-1].content)
        recent = _filter_dialogue_messages(state["messages"][:-1])
        decision = await classify_intent(self.fast_llm, latest, recent_messages=recent)
        # KHÔNG ghi RouteDecision vào state["messages"] để giữ sạch lịch sử & Prompt Cache
        return {"route": decision.route}

    async def decline_node(self, state: AgentState) -> dict[str, Any]:
        # Câu từ chối cố định từ server, tốn 0 token LLM
        return {"messages": [AIMessage(content=OUT_OF_SCOPE_REPLY)]}

    async def agent_node(self, state: AgentState) -> dict[str, Any]:
        tools = self.tool_registry.get_tools(state["role"])
        model = self.main_llm.bind_tools(tools) if tools else self.main_llm
        # Đặt SystemMessage tĩnh ở đầu để phần [Tools + System + History cũ] ăn Prompt Cache
        system_msg = SystemMessage(content=get_agent_system_prompt(state["role"]))
        reply = await model.ainvoke([system_msg, *state["messages"]])
        return {"messages": [reply]}

    async def read_tools_node(self, state: AgentState, config: RunnableConfig) -> dict[str, Any]:
        last_msg = state["messages"][-1]
        if not isinstance(last_msg, AIMessage) or not last_msg.tool_calls:
            return {"messages": []}

        tool_map = self.tool_registry.get_tool_map(state["role"])
        # Chạy song song toàn bộ read tool_calls trong cùng 1 lượt của Gemini (Parallel Tool Calling)
        results = await asyncio.gather(
            *(_execute_tool_call(tool_map, tc, config) for tc in last_msg.tool_calls)
        )
        return {"messages": list(results)}

    async def write_tools_node(self, state: AgentState, config: RunnableConfig) -> dict[str, Any]:
        last_msg = state["messages"][-1]
        if not isinstance(last_msg, AIMessage) or not last_msg.tool_calls:
            return {"messages": []}

        tool_map = self.tool_registry.get_tool_map(state["role"])
        # Chạy tuần tự để hỗ trợ interrupt() đóng băng đúng từng thao tác ghi
        results: list[ToolMessage] = []
        for tc in last_msg.tool_calls:
            results.append(await _execute_tool_call(tool_map, tc, config))
        return {"messages": results}
