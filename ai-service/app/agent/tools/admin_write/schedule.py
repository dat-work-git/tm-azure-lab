from datetime import date, timedelta
from typing import Any

from langchain_core.runnables import RunnableConfig
from langchain_core.tools import BaseTool, tool
from langgraph.func import task
from langgraph.types import interrupt
from pydantic import BaseModel, Field

from app.agent.tools.admin_write.common import extract_decision
from app.agent.tools.shaping import shape_tool_output
from app.auth.schemas import ActorContext
from app.clients.spring_client import SpringApiClient


class MarkScheduleEntryOffInput(BaseModel):
    employee_name: str = Field(
        min_length=1,
        description="Tên nhân viên cần cập nhật trạng thái OFF (ví dụ: 'Nguyễn Văn Minh' hoặc 'Minh').",
    )
    work_date: str = Field(
        description="Ngày làm việc cần cập nhật theo định dạng YYYY-MM-DD.",
    )
    off: bool = Field(
        default=True,
        description="True để đánh dấu nghỉ (OFF), False để hủy trạng thái OFF.",
    )
    shift_definition_id: int | None = Field(
        default=None,
        description="ID ca làm việc (tùy chọn, chỉ cần truyền khi nhân viên có nhiều ca trong cùng 1 ngày).",
    )


def build_schedule_write_tools(spring_client: SpringApiClient) -> list[BaseTool]:
    """Tạo các Admin Write Tools cho lịch làm việc với Human-in-the-Loop (interrupt/resume)."""

    # Bọc lệnh PATCH trong @task để Checkpointer cache kết quả nếu node bị replay nhiều lần
    @task
    async def _apply_mark_off_patch(
        entry_id: int,
        off: bool,
        expected_version: int,
        actor_data: dict[str, Any],
    ) -> Any:
        return await spring_client.patch(
            f"/service/schedules/entries/{entry_id}/off",
            ActorContext(**actor_data),
            {"off": off, "expectedVersion": expected_version},
        )

    @tool(args_schema=MarkScheduleEntryOffInput)
    async def mark_schedule_entry_off(
        employee_name: str,
        work_date: str,
        config: RunnableConfig,
        off: bool = True,
        shift_definition_id: int | None = None,
    ) -> str:
        """Đánh dấu hoặc hủy trạng thái OFF cho một ca làm việc của nhân viên (yêu cầu Admin xác nhận trước khi ghi)."""
        try:
            parsed_date = date.fromisoformat(work_date)
        except ValueError:
            return "work_date không đúng định dạng YYYY-MM-DD. Vui lòng truyền lại ngày hợp lệ."

        week_start = (parsed_date - timedelta(days=parsed_date.weekday())).isoformat()
        actor = config["configurable"]["actor"]

        schedules = await spring_client.get(
            "/service/schedules/management",
            actor,
            params={"weekStart": week_start},
        )
        if not isinstance(schedules, list):
            return "Dữ liệu lịch làm việc trả về từ backend không hợp lệ."

        query_name = employee_name.strip().lower()
        matched_schedules = [
            sched
            for sched in schedules
            if query_name in str(sched.get("userFullName") or "").lower()
        ]
        if not matched_schedules:
            return (
                f"Không tìm thấy nhân viên nào tên '{employee_name}' trong lịch tuần bắt đầu {week_start}."
            )
        if len(matched_schedules) > 1:
            names = [str(s.get("userFullName")) for s in matched_schedules]
            return (
                f"Có {len(matched_schedules)} nhân viên khớp tên '{employee_name}': {', '.join(names)}. "
                "Vui lòng hỏi lại Admin để xác định rõ họ tên đầy đủ."
            )

        target_schedule = matched_schedules[0]
        matched_name = str(target_schedule.get("userFullName"))
        entries = [
            entry
            for entry in (target_schedule.get("entries") or [])
            if entry.get("workDate") == work_date
        ]
        if shift_definition_id is not None:
            entries = [
                entry for entry in entries if entry.get("shiftDefinitionId") == shift_definition_id
            ]

        if not entries:
            return f"Nhân viên {matched_name} không có ca làm việc nào vào ngày {work_date}."
        if len(entries) > 1:
            shift_ids = [str(entry.get("shiftDefinitionId")) for entry in entries]
            return (
                f"Nhân viên {matched_name} có {len(entries)} ca trong ngày {work_date} "
                f"(shiftDefinitionId: {', '.join(shift_ids)}). "
                "Vui lòng hỏi Admin chọn rõ ca cần cập nhật."
            )

        target_entry = entries[0]
        entry_id = target_entry.get("id")
        entry_shift_id = target_entry.get("shiftDefinitionId")
        expected_version = target_schedule.get("version")
        if entry_id is None or expected_version is None:
            return "Thiếu entryId hoặc version của lịch tuần nên không thể cập nhật an toàn."

        action_label = "Đánh dấu OFF" if off else "Hủy trạng thái OFF"
        preview = {
            "action_type": "MARK_SCHEDULE_ENTRY_OFF",
            "title": "Xác nhận cập nhật trạng thái OFF lịch làm",
            "summary": f"{action_label} cho {matched_name} ngày {work_date} (ca #{entry_shift_id}, entry #{entry_id}).",
            "details": {
                "entry_id": entry_id,
                "user_id": target_schedule.get("userId"),
                "user_full_name": matched_name,
                "work_date": work_date,
                "shift_definition_id": entry_shift_id,
                "current_off": bool(target_entry.get("off", False)),
                "new_off": off,
                "expected_version": expected_version,
            },
        }

        # Đóng băng LangGraph tại đây cho tới khi Admin bấm Do it / Not this (Command(resume=...))
        resume_payload = interrupt(preview)
        decision = extract_decision(resume_payload)
        if decision != "APPROVE":
            return shape_tool_output(
                {
                    "status": "REJECTED",
                    "entryId": entry_id,
                    "userFullName": matched_name,
                    "workDate": work_date,
                    "message": "Admin đã từ chối thao tác. Không có thay đổi nào được thực hiện.",
                }
            )

        updated = await _apply_mark_off_patch(
            entry_id,
            off,
            expected_version,
            actor.model_dump(),
        )
        return shape_tool_output(
            {
                "status": "APPLIED",
                "entryId": entry_id,
                "userFullName": matched_name,
                "workDate": work_date,
                "off": off,
                "schedule": updated,
            }
        )

    return [mark_schedule_entry_off]
