from agent.BaseAgent import BaseAgent
from agent.rick import risk_control_agent
# 智能体id 与 对应的智能体实例
AGENTS: dict[int, BaseAgent] = {
    risk_control_agent.id(): risk_control_agent, #1001
}
