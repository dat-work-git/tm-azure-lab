from typing import Literal

from pydantic import BaseModel

UserRole = Literal["USER", "LEADER", "ADMIN", "SYSTEM_ADMIN"]


class ActorContext(BaseModel):
    user_id: int
    username: str
    email: str | None = None
    role: UserRole
    team_id: int | None = None
    auth_version: int = 0

    # Tự suy ra threadId cố định từ JWT đã verify, chống giả mạo từ client
    @property
    def thread_id(self) -> str:
        return f"user:{self.user_id}"
