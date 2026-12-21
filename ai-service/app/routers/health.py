from typing import Annotated

from fastapi import APIRouter, Depends
from pydantic import BaseModel

from app.config import Settings, get_settings
from app.dependencies import get_resources
from app.lifespan import AppResources

router = APIRouter(tags=["health"])


class HealthResponse(BaseModel):
    status: str
    service: str
    env: str
    http_client_ready: bool


@router.get("/health", response_model=HealthResponse)
async def health(
    settings: Annotated[Settings, Depends(get_settings)],
    resources: Annotated[AppResources, Depends(get_resources)],
) -> HealthResponse:
    return HealthResponse(
        status="ok",
        service=settings.app_name,
        env=settings.app_env,
        http_client_ready=not resources.http.is_closed,
    )
