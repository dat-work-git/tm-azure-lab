from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient
import jwt
import pytest

from app.auth.dependencies import INTERNAL_TOKEN_HEADER, get_current_actor
from app.auth.jwt_utils import create_python_to_java_token
from app.auth.schemas import ActorContext
from app.config import Settings, get_settings
from app.main import app


def _make_java_token(
    settings: Settings,
    *,
    secret: str | None = None,
    issuer: str | None = None,
    audience: str | None = None,
    expires_delta: timedelta = timedelta(seconds=60),
    role: str = "USER",
) -> str:
    now = datetime.now(timezone.utc)
    payload = {
        "iss": issuer or settings.jwt_issuer_java,
        "aud": audience or settings.jwt_issuer_python,
        "sub": "7",
        "username": "tester",
        "email": "tester@example.com",
        "role": role,
        "teamId": 2,
        "authVersion": 3,
        "iat": now,
        "exp": now + expires_delta,
    }
    return jwt.encode(
        payload,
        secret or settings.java_to_python_jwt_secret,
        algorithm=settings.jwt_algorithm,
    )


def test_missing_token_returns_401():
    with TestClient(app) as client:
        response = client.get("/internal/v1/whoami")
    assert response.status_code == 401


def test_wrong_secret_returns_401():
    settings = get_settings()
    token = _make_java_token(settings, secret="wrong-secret-key-with-at-least-32-bytes")
    with TestClient(app) as client:
        response = client.get("/internal/v1/whoami", headers={INTERNAL_TOKEN_HEADER: token})
    assert response.status_code == 401


def test_expired_token_returns_401():
    settings = get_settings()
    token = _make_java_token(settings, expires_delta=timedelta(seconds=-10))
    with TestClient(app) as client:
        response = client.get("/internal/v1/whoami", headers={INTERNAL_TOKEN_HEADER: token})
    assert response.status_code == 401
    assert response.json()["detail"] == "Internal token expired"


def test_wrong_issuer_or_audience_returns_401():
    settings = get_settings()
    bad_iss = _make_java_token(settings, issuer="evil-service")
    bad_aud = _make_java_token(settings, audience="other-service")
    with TestClient(app) as client:
        assert client.get("/internal/v1/whoami", headers={INTERNAL_TOKEN_HEADER: bad_iss}).status_code == 401
        assert client.get("/internal/v1/whoami", headers={INTERNAL_TOKEN_HEADER: bad_aud}).status_code == 401


def test_user_can_access_whoami_but_denied_admin_ping():
    settings = get_settings()
    token = _make_java_token(settings, role="USER")
    with TestClient(app) as client:
        whoami_resp = client.get("/internal/v1/whoami", headers={INTERNAL_TOKEN_HEADER: token})
        admin_resp = client.get("/internal/v1/admin-ping", headers={INTERNAL_TOKEN_HEADER: token})

    assert whoami_resp.status_code == 200
    assert whoami_resp.json() == {
        "user_id": 7,
        "username": "tester",
        "role": "USER",
        "thread_id": "user:7",
    }
    assert admin_resp.status_code == 403


def test_admin_can_access_admin_ping():
    settings = get_settings()
    token = _make_java_token(settings, role="ADMIN")
    with TestClient(app) as client:
        response = client.get("/internal/v1/admin-ping", headers={INTERNAL_TOKEN_HEADER: token})
    assert response.status_code == 200
    assert response.json() == {"status": "ok", "admin": "tester"}


def test_dependency_overrides_mocks_actor_without_header():
    # Tương đương @MockBean bên Spring Test: ghi đè Depends(get_current_actor) trong RAM
    app.dependency_overrides[get_current_actor] = lambda: ActorContext(
        user_id=99,
        username="mock_admin",
        role="SYSTEM_ADMIN",
        auth_version=1,
    )
    try:
        with TestClient(app) as client:
            response = client.get("/internal/v1/admin-ping")
        assert response.status_code == 200
        assert response.json() == {"status": "ok", "admin": "mock_admin"}
    finally:
        app.dependency_overrides.clear()


def test_create_python_to_java_token_scopes():
    settings = get_settings()
    actor = ActorContext(user_id=7, username="admin_a", role="ADMIN", auth_version=3)

    read_token = create_python_to_java_token(actor, settings, scope="ai:read")
    read_claims = jwt.decode(
        read_token,
        settings.python_to_java_jwt_secret,
        algorithms=[settings.jwt_algorithm],
        issuer=settings.jwt_issuer_python,
        audience=settings.jwt_issuer_java,
    )
    assert read_claims["scope"] == "ai:read"
    assert read_claims["sub"] == "7"
    assert read_claims["act"] == "ai-assistant"
    assert "jti" not in read_claims
    assert 25 <= (read_claims["exp"] - read_claims["iat"]) <= 31

    write_token = create_python_to_java_token(
        actor,
        settings,
        scope="ai:write",
        http_method="patch",
        path="/service/schedules/entries/452/off",
    )
    write_claims = jwt.decode(
        write_token,
        settings.python_to_java_jwt_secret,
        algorithms=[settings.jwt_algorithm],
        issuer=settings.jwt_issuer_python,
        audience=settings.jwt_issuer_java,
    )
    assert write_claims["scope"] == "ai:write"
    assert write_claims["httpMethod"] == "PATCH"
    assert write_claims["path"] == "/service/schedules/entries/452/off"
    assert len(write_claims["jti"]) > 10
    assert 10 <= (write_claims["exp"] - write_claims["iat"]) <= 16

    with pytest.raises(ValueError):
        create_python_to_java_token(actor, settings, scope="ai:write")
