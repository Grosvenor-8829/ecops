package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.entity.RunSnapshotEvent;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 快照事件 Mapper。
 */
public interface RunSnapshotEventMapper extends BaseMapper<RunSnapshotEvent> {

    /**
     * 按任务查询事件，严格按 id 升序，保证回放顺序与发生顺序一致。
     */
    @Select("""
            SELECT *
              FROM run_snapshot_event
             WHERE task_id = #{taskId}
               AND is_deleted = 0
             ORDER BY id ASC
            """)
    List<RunSnapshotEvent> selectByTaskIdOrderById(@Param("taskId") Long taskId);
}
