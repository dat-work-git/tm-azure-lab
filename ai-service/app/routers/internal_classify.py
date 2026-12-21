from fastapi import APIRouter
from pydantic import BaseModel, Field, field_validator

from app.agent.router import RouteDecision, classify_intent
from app.auth.dependencies import CurrentActorDep
from app.dependencies import FastLlmDep

router = APIRouter(prefix="/internal/v1", tags=["internal-classify"])


class ClassifyRequest(BaseModel):
    message: str = Field(min_length=1, max_length=1000)

    # Tự động cắt khoảng trắng và chặn chuỗi toàn dấu cách trước khi vào route
    @field_validator("message")
    @classmethod
    def must_not_be_blank(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned:
            raise ValueError("Tin nhắn không được để trống")
        return cleaned


@router.post("/classify")
async def classify(
    body: ClassifyRequest,
    actor: CurrentActorDep,
    llm: FastLlmDep,
) -> RouteDecision:
    return await classify_intent(llm, body.message)
