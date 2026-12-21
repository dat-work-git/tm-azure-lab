from typing import Annotated, NotRequired, TypedDict

from langchain_core.messages import BaseMessage
from langgraph.graph.message import add_messages

from app.agent.router import RouteType
from app.auth.schemas import UserRole


class AgentState(TypedDict):
    # `add_messages`: có tin mới thì nối đuôi vào lịch sử, không ghi đè
    messages: Annotated[list[BaseMessage], add_messages]
    role: UserRole
    # Không có reducer -> mỗi lượt router_node trả kết quả mới sẽ ghi đè giá trị cũ
    route: NotRequired[RouteType]
