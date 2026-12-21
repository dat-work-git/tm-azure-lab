from functools import lru_cache
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    app_name: str = "tm-ai-service"
    app_env: str = "local"
    spring_api_base_url: str = "http://localhost:9000"
    http_timeout_seconds: float = 10.0

    # Tách riêng 2 secret cho 2 chiều Java -> Python và Python -> Java (>=32 bytes cho HS256)
    java_to_python_jwt_secret: str = "dev-only-java-to-python-secret-change-me-32b"
    python_to_java_jwt_secret: str = "dev-only-python-to-java-secret-change-me-32b"
    jwt_algorithm: str = "HS256"
    jwt_issuer_java: str = "tm-backend"
    jwt_issuer_python: str = "tm-ai-service"

    llm_provider: str = "google_genai"
    llm_model: str = "gemini-2.5-flash"
    llm_fast_model: str = "gemini-2.5-flash-lite"
    gemini_api_key: str = ""
    use_vertex_ai: bool = False
    google_application_credentials: str = ""
    google_cloud_project: str = ""
    google_cloud_location: str = "us-central1"

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")


# Tương đương @ConfigurationProperties + @Bean Singleton bên Spring
@lru_cache
def get_settings() -> Settings:
    return Settings()
