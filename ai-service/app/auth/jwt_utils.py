from datetime import datetime, timedelta, timezone
from typing import Literal
import uuid

from fastapi import HTTPException, status
import jwt
from pydantic import ValidationError

from app.auth.schemas import ActorContext
from app.config import Settings

READ_TOKEN_TTL_SECONDS = 30
WRITE_TOKEN_TTL_SECONDS = 15


def verify_java_token(token: str, settings: Settings) -> ActorContext:
    """Giải mã và xác thực JWT ngắn hạn do Spring Boot ký sang."""
    try:
        payload = jwt.decode(
            token,
            settings.java_to_python_jwt_secret,
            algorithms=[settings.jwt_algorithm],
            issuer=settings.jwt_issuer_java,
            audience=settings.jwt_issuer_python,
            options={"require": ["sub", "exp", "iss", "aud", "username", "role", "authVersion"]},
        )
        return ActorContext(
            user_id=int(payload["sub"]),
            username=payload["username"],
            email=payload.get("email"),
            role=payload["role"],
            team_id=payload.get("teamId"),
            auth_version=int(payload["authVersion"]),
        )
    except jwt.ExpiredSignatureError as exc:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Internal token expired") from exc
    except (jwt.InvalidTokenError, ValidationError, ValueError, KeyError) as exc:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid internal token") from exc


def create_python_to_java_token(
    actor: ActorContext,
    settings: Settings,
    scope: Literal["ai:read", "ai:write"] = "ai:read",
    http_method: str | None = None,
    path: str | None = None,
) -> str:
    """Ký JWT ngắn hạn để Tool bên Python gọi ngược sang Cổng @Order(1) của Java."""
    now = datetime.now(timezone.utc)
    ttl_seconds = READ_TOKEN_TTL_SECONDS if scope == "ai:read" else WRITE_TOKEN_TTL_SECONDS

    claims: dict[str, object] = {
        "iss": settings.jwt_issuer_python,
        "aud": settings.jwt_issuer_java,
        "sub": str(actor.user_id),
        "username": actor.username,
        "role": actor.role,
        "authVersion": actor.auth_version,
        "scope": scope,
        "act": "ai-assistant",
        "iat": now,
        "exp": now + timedelta(seconds=ttl_seconds),
    }

    if scope == "ai:write":
        if not http_method or not path:
            raise ValueError("ai:write token requires http_method and path")
        # Write token kèm jti (single-use) + khóa đích danh method/path
        claims["jti"] = str(uuid.uuid4())
        claims["httpMethod"] = http_method.upper()
        claims["path"] = path

    return jwt.encode(claims, settings.python_to_java_jwt_secret, algorithm=settings.jwt_algorithm)
