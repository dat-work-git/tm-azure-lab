from pathlib import Path

from google.oauth2 import service_account
from langchain.chat_models import init_chat_model
from langchain_core.language_models import BaseChatModel
from langchain_google_genai import ChatGoogleGenerativeAI

from app.config import Settings

CLOUD_PLATFORM_SCOPES = ("https://www.googleapis.com/auth/cloud-platform",)


def is_llm_configured(settings: Settings) -> bool:
    """Kiểm tra đã cấu hình Vertex AI (Service Account JSON) hoặc AI Studio API Key chưa."""
    if settings.use_vertex_ai:
        cred_path = settings.google_application_credentials.strip()
        return bool(cred_path) and Path(cred_path).is_file()
    return bool(settings.gemini_api_key.strip())


#  tạo đúng 1 giao diện BaseChatModel dùng chung
def build_chat_model(
    settings: Settings,
    model_name: str,
    temperature: float = 0,
) -> BaseChatModel:
    if settings.use_vertex_ai:
        cred_path = settings.google_application_credentials.strip()
        creds = service_account.Credentials.from_service_account_file(
            cred_path,
            scopes=CLOUD_PLATFORM_SCOPES,
        )
        project = settings.google_cloud_project.strip() or creds.project_id
        location = settings.google_cloud_location.strip() or "us-central1"
        return ChatGoogleGenerativeAI(
            model=model_name,
            vertexai=True,
            project=project,
            location=location,
            credentials=creds,
            temperature=temperature,
        )

    return init_chat_model(
        model=model_name,
        model_provider=settings.llm_provider,
        api_key=settings.gemini_api_key,
        temperature=temperature,
    )
