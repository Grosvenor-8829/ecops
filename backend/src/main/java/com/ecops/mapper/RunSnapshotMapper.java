package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.entity.RunSnapshot;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 运行快照 Mapper。
 */
public interface RunSnapshotMapper extends BaseMapper<RunSnapshot> {

    /**
     * 查询任务对应的快照（一任务一份，取最早一条）。
     */
    @Select("""
            SELECT *
              FROM run_snapshot
             WHERE task_id = #{taskId}
               AND is_deleted = 0
             ORDER BY id ASC
             LIMIT 1
            """)
    RunSnapshot selectByTaskId(@Param("taskId") Long taskId);
}
