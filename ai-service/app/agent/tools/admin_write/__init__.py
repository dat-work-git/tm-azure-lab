from langchain_core.tools import BaseTool

from app.agent.tools.admin_write.contract import build_contract_write_tools
from app.agent.tools.admin_write.schedule import build_schedule_write_tools
from app.clients.spring_client import SpringApiClient


def build_admin_write_tools(spring_client: SpringApiClient) -> list[BaseTool]:
    """Gom toàn bộ Admin Write Tools theo thứ tự cố định để bảo vệ Prompt Cache."""
    return [
        *build_schedule_write_tools(spring_client),
        *build_contract_write_tools(spring_client),
    ]
