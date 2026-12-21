import asyncio
from datetime import date

from langchain_core.runnables import RunnableConfig
from langchain_core.tools import BaseTool, tool
from pydantic import BaseModel, Field

from app.agent.tools.shaping import shape_tool_output
from app.clients.spring_client import SpringApiClient


class TodayDailyReportsInput(BaseModel):
    team_id: int | None = Field(
        default=None,
        description="ID team cần lọc; bỏ trống để xem tất cả team.",
    )


class RevenueReportInput(BaseModel):
    from_date: str | None = Field(
        default=None,
        description="Ngày bắt đầu theo định dạng YYYY-MM-DD (tùy chọn).",
    )
    to_date: str | None = Field(
        default=None,
        description="Ngày kết thúc theo định dạng YYYY-MM-DD (tùy chọn).",
    )


class ScheduleOverviewInput(BaseModel):
    week_start: str = Field(
        description="Ngày thứ Hai bắt đầu tuần theo định dạng YYYY-MM-DD.",
    )


def build_admin_read_tools(spring_client: SpringApiClient) -> list[BaseTool]:
    """Tạo danh sách 4 Admin Read Tools theo thứ tự cố định."""

    @tool(args_schema=TodayDailyReportsInput)
    async def get_today_daily_reports(
        config: RunnableConfig,
        team_id: int | None = None,
    ) -> str:
        """Xem tổng quan nộp daily report hôm nay và danh sách thành viên (đã nộp / chưa nộp)."""
        # Lấy actor từ config runtime thay vì AgentState để không lưu thông tin auth thừa vào Checkpointer
        actor = config["configurable"]["actor"]
        base_params = {"teamId": team_id}
        overview, submissions = await asyncio.gather(
            spring_client.get("/service/daily-reports/overview/today", actor, base_params),
            spring_client.get(
                "/service/daily-reports/submissions/today",
                actor,
                {**base_params, "page": 0, "size": 30},
            ),
        )
        return shape_tool_output({"overview": overview, "submissions": submissions})

    @tool(args_schema=RevenueReportInput)
    async def get_revenue_report(
        config: RunnableConfig,
        from_date: str | None = None,
        to_date: str | None = None,
    ) -> str:
        """Xem báo cáo doanh thu tổng công ty và chi tiết doanh thu theo từng team."""
        actor = config["configurable"]["actor"]
        params = {"from": from_date, "to": to_date}
        summary, by_team = await asyncio.gather(
            spring_client.get("/service/contracts/revenue/summary", actor, params),
            spring_client.get("/service/contracts/revenue/by-team", actor, params),
        )
        return shape_tool_output({"summary": summary, "byTeam": by_team})

    @tool
    async def get_current_payroll_status(config: RunnableConfig) -> str:
        """Xem kỳ lương hiện tại và trạng thái nguồn dữ liệu / thành viên chưa đồng bộ cấu hình."""
        actor = config["configurable"]["actor"]
        current = await spring_client.get("/service/payroll/periods/current", actor)
        if not current or not current.get("id"):
            return shape_tool_output({"message": "Hiện chưa có kỳ lương nào đang mở."})

        source_status = await spring_client.get(
            f"/service/payroll/periods/{current['id']}/source-status",
            actor,
        )
        return shape_tool_output({"period": current, "sourceStatus": source_status})

    @tool(args_schema=ScheduleOverviewInput)
    async def get_schedule_overview(
        week_start: str,
        config: RunnableConfig,
    ) -> str:
        """Xem tổng quan lịch làm việc của tất cả các team trong một tuần (week_start là thứ Hai)."""
        try:
            parse = date.fromisoformat(week_start)
        except ValueError:
            return "week_start không đúng định dạng (YYYY-MM-DD)"

        if parse.weekday() != 0:
            return "week_start phải là ngày thứ Hai (YYYY-MM-DD)"
        
        actor = config["configurable"]["actor"]
        data = await spring_client.get("/service/schedules/teams-overview", actor, params={"weekStart": week_start})

        return shape_tool_output(data)

    return [
        get_today_daily_reports,
        get_revenue_report,
        get_current_payroll_status,
        get_schedule_overview,
    ]
