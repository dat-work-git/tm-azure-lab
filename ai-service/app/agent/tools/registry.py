from langchain_core.tools import BaseTool

from app.agent.tools.admin_read import build_admin_read_tools
from app.agent.tools.admin_write import build_admin_write_tools
from app.auth.schemas import UserRole
from app.clients.spring_client import SpringApiClient


class ToolRegistry:
    def __init__(self, spring_client: SpringApiClient | None):
        if spring_client is not None:
            read_tools = build_admin_read_tools(spring_client)
            write_tools = build_admin_write_tools(spring_client)
        else:
            read_tools = []
            write_tools = []

        # Giữ nguyên thứ tự list tool cố định theo role (read trước, write sau) để bảo vệ Prompt Cache
        self._admin_tools: list[BaseTool] = [*read_tools, *write_tools]
        self._write_tool_names: set[str] = {tool_obj.name for tool_obj in write_tools}
        self._user_tools: list[BaseTool] = []

    def get_tools(self, role: UserRole) -> list[BaseTool]:
        if role in ("ADMIN", "SYSTEM_ADMIN"):
            return self._admin_tools
        return self._user_tools

    def get_tool_map(self, role: UserRole) -> dict[str, BaseTool]:
        return {tool_obj.name: tool_obj for tool_obj in self.get_tools(role)}

    def is_write_tool(self, tool_name: str) -> bool:
        return tool_name in self._write_tool_names
