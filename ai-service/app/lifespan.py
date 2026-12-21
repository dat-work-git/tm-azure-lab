from contextlib import asynccontextmanager
from dataclasses import dataclass
from typing import Any

import httpx
from fastapi import FastAPI
from langchain_core.language_models import BaseChatModel

from app.agent.graph import build_chat_graph
from app.agent.llm import build_chat_model, is_llm_configured
from app.clients.spring_client import SpringApiClient
from app.config import get_settings


@dataclass
class AppResources:
    http: httpx.AsyncClient
    spring_client: SpringApiClient | None = None
    llm: BaseChatModel | None = None
    fast_llm: BaseChatModel | None = None
    chat_graph: Any | None = None


@asynccontextmanager
async def lifespan(app: FastAPI):
    settings = get_settings()
    # Tương đương @PostConstruct: khởi tạo Singleton resource dùng chung cho cả app
    http = httpx.AsyncClient(
        base_url=settings.spring_api_base_url,
        timeout=httpx.Timeout(settings.http_timeout_seconds),
    )
    spring_client = SpringApiClient(http=http, settings=settings)
    # Khởi tạo 2 model Singleton qua LangChain: flash cho Agent, flash-lite cho Router
    llm: BaseChatModel | None = None
    fast_llm: BaseChatModel | None = None
    chat_graph: Any | None = None
    if is_llm_configured(settings):
        llm = build_chat_model(settings, settings.llm_model)
        fast_llm = build_chat_model(settings, settings.llm_fast_model)
        chat_graph = build_chat_graph(
            main_llm=llm,
            fast_llm=fast_llm,
            spring_client=spring_client,
        )

    app.state.resources = AppResources(
        http=http,
        spring_client=spring_client,
        llm=llm,
        fast_llm=fast_llm,
        chat_graph=chat_graph,
    )
    try:
        yield
    finally:
        # Tương đương @PreDestroy: đóng connection pool khi server tắt
        await http.aclose()
