from typing import Annotated, Any

from fastapi import Depends, HTTPException, Request, status
from langchain_core.language_models import BaseChatModel

from app.lifespan import AppResources


# Lấy Singleton resource từ lifespan để tiêm vào route qua Depends
def get_resources(request: Request) -> AppResources:
    return request.app.state.resources


def get_llm(resources: Annotated[AppResources, Depends(get_resources)]) -> BaseChatModel:
    if resources.llm is None:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="LLM is not configured (missing GEMINI_API_KEY)",
        )
    return resources.llm


def get_fast_llm(resources: Annotated[AppResources, Depends(get_resources)]) -> BaseChatModel:
    if resources.fast_llm is None:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Fast LLM is not configured (missing GEMINI_API_KEY)",
        )
    return resources.fast_llm


def get_chat_graph(resources: Annotated[AppResources, Depends(get_resources)]) -> Any:
    if resources.chat_graph is None:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Chat graph is not configured (missing GEMINI_API_KEY)",
        )
    return resources.chat_graph


LlmDep = Annotated[BaseChatModel, Depends(get_llm)]
FastLlmDep = Annotated[BaseChatModel, Depends(get_fast_llm)]
ChatGraphDep = Annotated[Any, Depends(get_chat_graph)]
