package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.entity.AgentApproval;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * Agent 审批 Mapper。
 * <p>{@link #compareAndSetStatus} 通过 {@code WHERE status = from} 实现数据库级状态流转校验，
 * 并发审批时只有一个请求能成功推进状态，其余请求走幂等返回。</p>
 */
public interface AgentApprovalMapper extends BaseMapper<AgentApproval> {

    /**
     * 按 actionId 查询审批记录（逻辑删除过滤）。
     */
    @Select("""
            SELECT *
              FROM agent_approval
             WHERE action_id = #{actionId}
               AND is_deleted = 0
             LIMIT 1
            """)
    AgentApproval selectByActionId(@Param("actionId") String actionId);

    /**
     * 原子状态流转：仅当当前状态等于 {@code from} 时更新为 {@code to}。
     *
     * @return 受影响行数；1 表示本次请求抢到状态推进权，0 表示已被并发请求推进
     */
    @Update("""
            UPDATE agent_approval
               SET status = #{to},
                   updated_at = NOW()
             WHERE action_id = #{actionId}
               AND status = #{from}
               AND is_deleted = 0
            """)
    int compareAndSetStatus(@Param("actionId") String actionId,
                            @Param("from") String from,
                            @Param("to") String to);
}
