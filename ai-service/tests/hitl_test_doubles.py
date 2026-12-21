import uuid

from langchain_core.messages import AIMessage, BaseMessage

from app.agent.router import RouteDecision
from app.auth.schemas import ActorContext


class FakeRouterRunnable:
    async def ainvoke(self, messages: list[BaseMessage]) -> RouteDecision:
        return RouteDecision(route="operational", reason="Yêu cầu thao tác dữ liệu nội bộ.")


class FakeRouterLlm:
    def with_structured_output(self, schema):
        return FakeRouterRunnable()


class ScriptedBoundModel:
    def __init__(self, parent_llm):
        self._parent = parent_llm

    async def ainvoke(self, messages: list[BaseMessage]) -> AIMessage:
        self._parent.calls.append(list(messages))
        idx = len(self._parent.calls) - 1
        template = self._parent.scripted_replies[min(idx, len(self._parent.scripted_replies) - 1)]
        return template.model_copy(update={"id": f"ai_{uuid.uuid4()}"})


class ScriptedToolLlm:
    def __init__(self, scripted_replies: list[AIMessage]):
        self.scripted_replies = scripted_replies
        self.calls: list[list[BaseMessage]] = []

    def bind_tools(self, tools):
        return ScriptedBoundModel(self)

    async def ainvoke(self, messages: list[BaseMessage]) -> AIMessage:
        self.calls.append(list(messages))
        idx = len(self.calls) - 1
        template = self.scripted_replies[min(idx, len(self.scripted_replies) - 1)]
        return template.model_copy(update={"id": f"ai_{uuid.uuid4()}"})


def admin_actor() -> ActorContext:
    return ActorContext(user_id=7, username="admin_a", role="ADMIN", auth_version=1)
