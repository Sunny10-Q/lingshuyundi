from dataclasses import dataclass
from typing import AsyncIterable, Optional

from langchain.agents import create_agent
from langchain_core.language_models import BaseChatModel
from langchain_core.messages import SystemMessage, HumanMessage
from langgraph.graph.state import CompiledStateGraph

from BaseAgent import BaseAgent, parse_agent_response
from categorie import category_predictor
from prompts import system_prompt_config
from config import logger



@dataclass
class ParcelItemCheckResponse:
    """物品检查响应数据结构"""
    itemName:str #物品名称
    categoryId:int #物品类别ID
    categoryName:str #物品类别名称
    isProhibited:bool #是否违禁
    reason:str #原因说明

class ParcelItemCheckAgent(BaseAgent):

    def __init__(self, provider:str ="openai"):
        self.provider: str = provider
        self.llm:Optional[BaseChatModel]=None
        self.agent: Optional[CompiledStateGraph] = None

    # 初始化
    async def init(self):

        self.llm=super().init_llm(provider=self.provider)
        # 创建agent
        self.agent=create_agent(
            model=self.llm,
        )



    async def execute_one_shot(self, question: str, session_id: str, user_token: str):
        """
        执行物品分类检查（非流式/一次性输出）

        :param question: 用户输入的物品名称
        :param session_id: 会话 ID
        :param user_token: 用户令牌
        :return: 包含完整响应的字符串
        """
        #预测物品类别
        predict_result=category_predictor.predict(question)

        #判断置信度是否大于等于90%，有则返回结果，没有就走兜底llm
        if predict_result.confidence >=0.9:
            return ParcelItemCheckResponse(
                itemName=predict_result.text,
                categoryId=predict_result.category_id,
                categoryName=predict_result.category_name,
                isProhibited=predict_result.category_id==1020,
                reason=f"该物品属于{predict_result.category_name}，置信度{predict_result.confidence:.2%}"
            )
        logger.info(f"物品分类置信度低于90%，预测结果为{predict_result}，调用LLM进行判断")

        prompts = [
            SystemMessage(system_prompt_config.chat_parcel_item_check_message),
            HumanMessage(question)
        ]

        result = await self.agent.ainvoke({"messages": prompts})
        return parse_agent_response(result, ParcelItemCheckResponse)



    def id(self) -> int:
        return 1004

    async def session_detail(self, user_id: int, session_id: str) -> list:
        raise NotImplementedError("暂不提供实现.")

    async def delete_session(self, session_id: str):
        raise NotImplementedError("暂不提供实现.")


    async def execute(self, question: str, session_id: str, user_token: str) -> AsyncIterable[str]:
        raise NotImplementedError("暂不提供实现.")

    def is_streaming(self) -> bool:
        return False

# 全局智能体实例
parcel_item_check_agent = ParcelItemCheckAgent()