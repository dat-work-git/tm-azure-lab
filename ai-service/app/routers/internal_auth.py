from typing import Annotated

from fastapi import APIRouter, Depends
from pydantic import BaseModel

from app.auth.dependencies import CurrentActorDep, require_roles
from app.auth.schemas import ActorContext, UserRole

router = APIRouter(prefix="/internal/v1", tags=["internal-auth"])


class WhoAmIResponse(BaseModel):
    user_id: int
    username: str
    role: UserRole
    thread_id: str


@router.get("/whoami")
async def whoami(actor: CurrentActorDep) -> WhoAmIResponse:
    return WhoAmIResponse(
        user_id=actor.user_id,
        username=actor.username,
        role=actor.role,
        thread_id=actor.thread_id,
    )


@router.get("/admin-ping")
async def admin_ping(
    actor: Annotated[ActorContext, Depends(require_roles("ADMIN", "SYSTEM_ADMIN"))],
) -> dict[str, str]:
    return {"status": "ok", "admin": actor.username}
