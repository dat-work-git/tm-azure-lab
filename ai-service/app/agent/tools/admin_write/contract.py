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

MAX_CONTRACT_NOTE_LENGTH = 500


class UpdateContractCommissionInput(BaseModel):
    collected: bool = Field(
        description="True để đánh dấu đã thu hoa hồng, False để hủy đánh dấu đã thu.",
    )
    contract_id: int | None = Field(
        default=None,
        gt=0,
        description="ID hợp đồng (truyền khi Admin cung cấp trực tiếp số ID hợp đồng).",
    )
    keyword: str | None = Field(
        default=None,
        description="Từ khóa tìm hợp đồng theo địa chỉ hoặc tên nhân viên sở hữu hợp đồng khi chưa biết ID.",
    )


class UpdateContractNoteInput(BaseModel):
    note: str = Field(
        description="Nội dung ghi chú mới cho hợp đồng (tối đa 500 ký tự).",
    )
    contract_id: int | None = Field(
        default=None,
        gt=0,
        description="ID hợp đồng (truyền khi Admin cung cấp trực tiếp số ID hợp đồng).",
    )
    keyword: str | None = Field(
        default=None,
        description="Từ khóa tìm hợp đồng theo địa chỉ hoặc tên nhân viên sở hữu hợp đồng khi chưa biết ID.",
    )


async def _resolve_contract_for_patch(
    spring_client: SpringApiClient,
    actor: ActorContext,
    contract_id: int | None,
    keyword: str | None,
) -> tuple[dict[str, Any] | None, int | None, int | None, str | None]:
    """Tra cứu duy nhất một hợp đồng và đảm bảo đủ id/version để PATCH an toàn."""
    clean_keyword = keyword.strip() if keyword else ""
    if contract_id is None and not clean_keyword:
        return (
            None,
            None,
            None,
            "Thiếu thông tin xác định hợp đồng. Vui lòng hỏi lại Admin cung cấp ID hợp đồng hoặc từ khóa địa chỉ/nhân viên.",
        )

    if contract_id is not None:
        contract = await spring_client.get(f"/service/contracts/{contract_id}", actor)
        if not isinstance(contract, dict) or contract.get("id") is None:
            return None, None, None, f"Không tìm thấy hợp đồng #{contract_id} trên hệ thống."
    else:
        page_data = await spring_client.get(
            "/service/contracts",
            actor,
            params={"status": "ACTIVE", "keyword": clean_keyword, "page": 0, "size": 10},
        )
        if not isinstance(page_data, dict) or not isinstance(page_data.get("content"), list):
            return None, None, None, "Dữ liệu danh sách hợp đồng trả về từ backend không hợp lệ."

        items = page_data["content"]
        if not items:
            return None, None, None, f"Không tìm thấy hợp đồng ACTIVE nào khớp từ khóa '{clean_keyword}'."

        if len(items) > 1:
            candidates = [
                f"#{item.get('id')} ({item.get('address') or 'không rõ địa chỉ'} - {item.get('ownerDisplayName') or 'không rõ nhân viên'})"
                for item in items
            ]
            return (
                None,
                None,
                None,
                f"Tìm thấy {len(items)} hợp đồng khớp từ khóa '{clean_keyword}': {', '.join(candidates)}. "
                "Vui lòng hỏi lại Admin để chọn rõ ID hợp đồng cần cập nhật.",
            )

        contract = items[0]
        if not isinstance(contract, dict) or contract.get("id") is None:
            return None, None, None, "Dữ liệu hợp đồng trả về từ backend không hợp lệ."

    resolved_id = contract.get("id")
    expected_version = contract.get("version")
    if resolved_id is None or expected_version is None:
        return (
            None,
            None,
            None,
            "Thiếu contractId hoặc version của hợp đồng nên không thể cập nhật an toàn.",
        )

    return contract, int(resolved_id), int(expected_version), None


def _build_rejected_output(contract: dict[str, Any], resolved_id: int) -> str:
    return shape_tool_output(
        {
            "status": "REJECTED",
            "contractId": resolved_id,
            "address": contract.get("address"),
            "ownerDisplayName": contract.get("ownerDisplayName"),
            "message": "Admin đã từ chối thao tác. Không có thay đổi nào được thực hiện.",
        }
    )


def build_contract_write_tools(spring_client: SpringApiClient) -> list[BaseTool]:
    """Tạo các Admin Write Tools cho hợp đồng với Human-in-the-Loop (interrupt/resume)."""

    # Bọc PATCH trong @task để Checkpointer cache kết quả nếu graph replay nhiều interrupt
    @task
    async def _apply_commission_patch(
        contract_id: int,
        collected: bool,
        expected_version: int,
        actor_data: dict[str, Any],
    ) -> Any:
        return await spring_client.patch(
            f"/service/contracts/{contract_id}/commission-collection",
            ActorContext(**actor_data),
            {"collected": collected, "expectedVersion": expected_version},
        )

    @task
    async def _apply_note_patch(
        contract_id: int,
        note: str,
        expected_version: int,
        actor_data: dict[str, Any],
    ) -> Any:
        return await spring_client.patch(
            f"/service/contracts/{contract_id}/note",
            ActorContext(**actor_data),
            {"note": note, "expectedVersion": expected_version},
        )

    @tool(args_schema=UpdateContractCommissionInput)
    async def update_contract_commission_collected(
        collected: bool,
        config: RunnableConfig,
        contract_id: int | None = None,
        keyword: str | None = None,
    ) -> str:
        """Đánh dấu đã thu hoặc hủy đánh dấu đã thu hoa hồng cho một hợp đồng (yêu cầu Admin xác nhận trước khi ghi)."""
        actor = config["configurable"]["actor"]
        contract, resolved_id, expected_version, error_message = await _resolve_contract_for_patch(
            spring_client,
            actor,
            contract_id,
            keyword,
        )
        if error_message is not None or contract is None or resolved_id is None or expected_version is None:
            return error_message or "Không thể xác định hợp đồng."

        action_label = "Đánh dấu ĐÃ THU hoa hồng" if collected else "Hủy đánh dấu ĐÃ THU hoa hồng"
        address = contract.get("address") or "không rõ địa chỉ"
        owner_name = contract.get("ownerDisplayName") or "không rõ nhân viên"
        preview = {
            "action_type": "UPDATE_CONTRACT_COMMISSION_COLLECTED",
            "title": "Xác nhận cập nhật trạng thái thu hoa hồng",
            "summary": f"{action_label} cho hợp đồng #{resolved_id} ({address} - {owner_name}).",
            "details": {
                "contract_id": resolved_id,
                "address": contract.get("address"),
                "owner_display_name": contract.get("ownerDisplayName"),
                "closed_date": contract.get("closedDate"),
                "current_collected": bool(contract.get("commissionCollected", False)),
                "new_collected": collected,
                "expected_version": expected_version,
            },
        }

        # Đóng băng LangGraph tại đây cho tới khi Admin gửi Command(resume=...)
        resume_payload = interrupt(preview)
        if extract_decision(resume_payload) != "APPROVE":
            return _build_rejected_output(contract, resolved_id)

        updated = await _apply_commission_patch(
            resolved_id,
            collected,
            expected_version,
            actor.model_dump(),
        )
        return shape_tool_output(
            {
                "status": "APPLIED",
                "contractId": resolved_id,
                "address": contract.get("address"),
                "ownerDisplayName": contract.get("ownerDisplayName"),
                "collected": collected,
                "contract": updated,
            }
        )

    @tool(args_schema=UpdateContractNoteInput)
    async def update_contract_note(
        note: str,
        config: RunnableConfig,
        contract_id: int | None = None,
        keyword: str | None = None,
    ) -> str:
        """Cập nhật ghi chú cho một hợp đồng (yêu cầu Admin xác nhận trước khi ghi)."""
        normalized_note = note.strip()
        if not normalized_note:
            return "Nội dung ghi chú không được để trống. Vui lòng nhập nội dung ghi chú (tối đa 500 ký tự)."
        if len(normalized_note) > MAX_CONTRACT_NOTE_LENGTH:
            return (
                f"Ghi chú vượt quá giới hạn {MAX_CONTRACT_NOTE_LENGTH} ký tự "
                f"(hiện tại {len(normalized_note)} ký tự). Vui lòng rút gọn ghi chú."
            )

        actor = config["configurable"]["actor"]
        contract, resolved_id, expected_version, error_message = await _resolve_contract_for_patch(
            spring_client,
            actor,
            contract_id,
            keyword,
        )
        if error_message is not None or contract is None or resolved_id is None or expected_version is None:
            return error_message or "Không thể xác định hợp đồng."

        address = contract.get("address") or "không rõ địa chỉ"
        owner_name = contract.get("ownerDisplayName") or "không rõ nhân viên"
        preview = {
            "action_type": "UPDATE_CONTRACT_NOTE",
            "title": "Xác nhận cập nhật ghi chú hợp đồng",
            "summary": f"Cập nhật ghi chú hợp đồng #{resolved_id} ({address} - {owner_name}).",
            "details": {
                "contract_id": resolved_id,
                "address": contract.get("address"),
                "owner_display_name": contract.get("ownerDisplayName"),
                "closed_date": contract.get("closedDate"),
                "current_note": contract.get("note"),
                "new_note": normalized_note,
                "expected_version": expected_version,
            },
        }

        # Đóng băng LangGraph tại đây cho tới khi Admin gửi Command(resume=...)
        resume_payload = interrupt(preview)
        if extract_decision(resume_payload) != "APPROVE":
            return _build_rejected_output(contract, resolved_id)

        updated = await _apply_note_patch(
            resolved_id,
            normalized_note,
            expected_version,
            actor.model_dump(),
        )
        return shape_tool_output(
            {
                "status": "APPLIED",
                "contractId": resolved_id,
                "address": contract.get("address"),
                "ownerDisplayName": contract.get("ownerDisplayName"),
                "note": normalized_note,
                "contract": updated,
            }
        )

    return [update_contract_commission_collected, update_contract_note]
