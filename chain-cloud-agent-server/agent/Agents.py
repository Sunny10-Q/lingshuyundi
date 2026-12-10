from agent.BaseAgent import BaseAgent
from agent.risk import risk_control_agent, refresh_token_risk_control_agent
from agent.carriage import compute_carriage_agent
from agent.categorie import parcel_item_check_agent

# 智能体id 与 对应的智能体实例
AGENTS: dict[int, BaseAgent] = {
    risk_control_agent.id(): risk_control_agent,  # 1001
    refresh_token_risk_control_agent.id(): refresh_token_risk_control_agent,  # 1002
    compute_carriage_agent.id(): compute_carriage_agent, # 1003
    parcel_item_check_agent.id(): parcel_item_check_agent  # 1004
}