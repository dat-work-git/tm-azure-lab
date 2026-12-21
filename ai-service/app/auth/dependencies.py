from typing import Annotated

from fastapi import Depends, Header, HTTPException, status

from app.auth.jwt_utils import verify_java_token
from app.auth.schemas import ActorContext, UserRole
from app.config import Settings, get_settings

INTERNAL_TOKEN_HEADER = "X-Internal-AI-Token"


# Đọc và xác thực JWT từ header nội bộ; tương đương Filter + @AuthenticationPrincipal bên Spring
def get_current_actor(
    settings: Annotated[Settings, Depends(get_settings)],
    token: Annotated[str | None, Header(alias=INTERNAL_TOKEN_HEADER)] = None,
) -> ActorContext:
    if not token:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail=f"Missing {INTERNAL_TOKEN_HEADER} header",
        )
    return verify_java_token(token, settings)


# Alias dùng lại gọn gàng cho mọi route cần xác thực
CurrentActorDep = Annotated[ActorContext, Depends(get_current_actor)]


# Dependency Factory kiểm tra quyền; tương đương @PreAuthorize("hasAnyRole(...)") bên Spring
def require_roles(*allowed_roles: UserRole):
    def checker(actor: CurrentActorDep) -> ActorContext:
        if actor.role not in allowed_roles:
            raise HTTPException(
                status_code=status.HTTP_403_FORBIDDEN,
                detail="Insufficient permissions",
            )
        return actor

    return checker
