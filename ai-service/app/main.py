import logging
import time

from fastapi import FastAPI, Request

from app.config import get_settings
from app.lifespan import lifespan
from app.routers.health import router as health_router
from app.routers.internal_auth import router as internal_auth_router
from app.routers.internal_chat import router as internal_chat_router
from app.routers.internal_classify import router as internal_classify_router

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s - %(message)s",
)
logger = logging.getLogger("tm-ai-service")

app = FastAPI(title=get_settings().app_name, lifespan=lifespan)


# Tương đương OncePerRequestFilter bên Spring: đo thời gian cho mọi request
@app.middleware("http")
async def timing_middleware(request: Request, call_next):
    start = time.perf_counter()
    response = await call_next(request)
    elapsed_ms = (time.perf_counter() - start) * 1000
    response.headers["X-Process-Time-Ms"] = f"{elapsed_ms:.1f}"
    logger.info("%s %s -> %s (%.1fms)", request.method, request.url.path, response.status_code, elapsed_ms)
    return response


app.include_router(health_router)
app.include_router(internal_auth_router)
app.include_router(internal_classify_router)
app.include_router(internal_chat_router)
