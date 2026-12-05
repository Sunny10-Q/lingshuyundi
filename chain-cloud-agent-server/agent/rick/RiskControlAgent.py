from dataclasses import dataclass
from enum import Enum
from typing import Optional

from langchain.agents import create_agent
from langchain_core.language_models import BaseChatModel
from langchain_core.messages import SystemMessage, HumanMessage

from agent.BaseAgent import *
from agent.prompts import system_prompt_config


class RiskLevel(Enum):
    """风险等级枚举"""
    LOW = "LOW"
    MEDIUM = "MEDIUM"
    HIGH = "HIGH"


@dataclass
class RiskLoginResponse:
    """登录风险响应（LangChain结构化输出）"""
    riskLevel: RiskLevel
    needCaptcha: bool
    reason: str


class RiskControlAgent(BaseAgent):

    def __init__(self, provider: str = "openai"):
        self.provider = provider
        self.llm: Optional[BaseChatModel] = None
        self.agent = None

    async def init(self):
        """初始化：创建 LLM + 创建 LangChain Agent"""
        # 1. 从 BaseAgent 继承的 LLM 初始化方法
        self.llm = super().init_llm(self.provider)

        # 2. 创建 Agent 并指定结构化输出格式
        self.agent = create_agent(
            model=self.llm
        )

    async def execute_one_shot(self, question, session_id, user_token):
        """非流式执行：调用LLM并解析结果"""
        # 1. 构建消息：SystemMessage(提示词) + HumanMessage(问题)
        prompts = [
            SystemMessage(system_prompt_config.chat_risk_message),
            HumanMessage(question)
        ]

        # 2. 调用 LLM
        result = await self.agent.ainvoke({"messages": prompts})

        # 3. 解析结构化结果
        return parse_agent_response(result, RiskLoginResponse)

    def id(self) -> int:
        return 1001

    def is_streaming(self) -> bool:
        return False

    async def execute(self, question, session_id, user_token):
        raise NotImplementedError("暂不提供流式实现")

    async def session_detail(self, user_id, session_id):
        raise NotImplementedError("暂不提供实现")

    async def delete_session(self, session_id):
        raise NotImplementedError("暂不提供实现")


# 全局单例
risk_control_agent = RiskControlAgent()