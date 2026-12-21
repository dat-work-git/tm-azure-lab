from typing import Any

import httpx

from app.auth.dependencies import INTERNAL_TOKEN_HEADER
from app.auth.jwt_utils import create_python_to_java_token
from app.auth.schemas import ActorContext
from app.config import Settings


class SpringApiError(Exception):
    def __init__(self, status_code: int, detail: str):
        self.status_code = status_code
        self.detail = detail
        super().__init__(f"Spring API ({status_code}): {detail}")


# Tương đương WebClient service gọi nội bộ sang Cổng @Order(1) của Spring Boot
class SpringApiClient:
    def __init__(self, http: httpx.AsyncClient, settings: Settings):
        self._http = http
        self._settings = settings

    async def get(
        self,
        path: str,
        actor: ActorContext,
        params: dict[str, Any] | None = None,
    ) -> Any:
        token = create_python_to_java_token(actor, self._settings, scope="ai:read")
        clean_params = {k: v for k, v in (params or {}).items() if v is not None}

        try:
            response = await self._http.get(
                path,
                params=clean_params,
                headers={INTERNAL_TOKEN_HEADER: token},
            )
        except httpx.HTTPError as exc:
            raise SpringApiError(503, f"Không kết nối được backend: {exc}") from exc

        return self._unwrap_response(response)

    async def patch(
        self,
        path: str,
        actor: ActorContext,
        json_body: dict[str, Any],
    ) -> Any:
        # Ký JWT write ngắn hạn 15s kèm jti single-use + khóa đích danh method & path
        token = create_python_to_java_token(
            actor,
            self._settings,
            scope="ai:write",
            http_method="PATCH",
            path=path,
        )

        try:
            response = await self._http.patch(
                path,
                json=json_body,
                headers={INTERNAL_TOKEN_HEADER: token},
            )
        except httpx.HTTPError as exc:
            raise SpringApiError(503, f"Không kết nối được backend: {exc}") from exc

        return self._unwrap_response(response)

    def _unwrap_response(self, response: httpx.Response) -> Any:
        if response.status_code >= 400:
            detail = self._extract_error_detail(response)
            raise SpringApiError(response.status_code, detail)

        payload = response.json()
        # Bóc vỏ DataResponse<T> chuẩn của Spring Boot để giữ dữ liệu nghiệp vụ sạch
        if isinstance(payload, dict) and "data" in payload and "status" in payload:
            return payload["data"]
        return payload

    @staticmethod
    def _extract_error_detail(response: httpx.Response) -> str:
        try:
            body = response.json()
            if isinstance(body, dict) and body.get("message"):
                return str(body["message"])
        except ValueError:
            pass
        return response.text[:200] or response.reason_phrase
