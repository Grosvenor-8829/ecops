package com.ecops.service.agent;

import java.util.List;

/**
 * Planner 规划结果。
 *
 * @param templateCode   匹配到的模板编码，未知类型为 UNKNOWN
 * @param agents         需要调用的 Agent 列表
 * @param manualRequired 是否标记人工介入
 * @param summary        规划说明，写入 Planner 步骤输出
 */
public record PlannerResult(String templateCode,
                            List<PlannedAgent> agents,
                            boolean manualRequired,
                            String summary) {
}
