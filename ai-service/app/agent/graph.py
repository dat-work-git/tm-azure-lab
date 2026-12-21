from typing import Any, Literal

from langchain_core.language_models import BaseChatModel
from langchain_core.messages import AIMessage
from langgraph.checkpoint.memory import MemorySaver
from langgraph.graph import END, START, StateGraph

from app.agent.nodes import ChatNodes, extract_message_text
from app.agent.state import AgentState
from app.agent.tools.registry import ToolRegistry
from app.clients.spring_client import SpringApiClient

__all__ = ["build_chat_graph", "extract_message_text"]


def build_chat_graph(
    main_llm: BaseChatModel,
    fast_llm: BaseChatModel,
    spring_client: SpringApiClient | None = None,
    checkpointer: Any | None = None,
):
    """Dựng và compile LangGraph StateGraph: router -> (decline | agent <-> read_tools)."""
    tool_registry = ToolRegistry(spring_client)
    nodes = ChatNodes(main_llm=main_llm, fast_llm=fast_llm, tool_registry=tool_registry)

    def route_after_router(state: AgentState) -> Literal["decline", "agent"]:
        if state.get("route") == "out_of_scope":
            return "decline"
        return "agent"

    def route_after_agent(state: AgentState) -> Literal["read_tools", "write_tools", "end"]:
        last_msg = state["messages"][-1]
        if isinstance(last_msg, AIMessage) and last_msg.tool_calls:
            if any(tool_registry.is_write_tool(tc["name"]) for tc in last_msg.tool_calls):
                return "write_tools"
            return "read_tools"
        return "end"

    builder = StateGraph(AgentState)
    builder.add_node("router", nodes.router_node)
    builder.add_node("decline", nodes.decline_node)
    builder.add_node("agent", nodes.agent_node)
    builder.add_node("read_tools", nodes.read_tools_node)
    builder.add_node("write_tools", nodes.write_tools_node)

    builder.add_edge(START, "router")
    builder.add_conditional_edges(
        "router",
        route_after_router,
        {"decline": "decline", "agent": "agent"},
    )
    builder.add_edge("decline", END)
    builder.add_conditional_edges(
        "agent",
        route_after_agent,
        {"read_tools": "read_tools", "write_tools": "write_tools", "end": END},
    )
    # Cạnh quay ngược tạo vòng lặp multi-step: chạy xong tool -> quay lại hỏi agent
    builder.add_edge("read_tools", "agent")
    builder.add_edge("write_tools", "agent")

    return builder.compile(checkpointer=checkpointer or MemorySaver())
