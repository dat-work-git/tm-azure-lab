from fastapi.testclient import TestClient

from app.main import app


def test_health_returns_ok_and_timing_header():
    # Dùng khối with để FastAPI chạy lifespan (khởi tạo & đóng AppResources)
    with TestClient(app) as client:
        response = client.get("/health")

    assert response.status_code == 200
    assert response.json() == {
        "status": "ok",
        "service": "tm-ai-service",
        "env": "local",
        "http_client_ready": True,
    }
    timing = response.headers.get("X-Process-Time-Ms")
    assert timing is not None
    assert float(timing) >= 0.0
