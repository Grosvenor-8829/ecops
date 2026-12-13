package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.entity.ExperimentRun;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 实验运行记录 Mapper。
 */
public interface ExperimentRunMapper extends BaseMapper<ExperimentRun> {

    /**
     * 按批次查询实验记录，按 id 升序返回，保证 CSV 行顺序稳定。
     */
    @Select("""
            SELECT *
              FROM experiment_run
             WHERE batch = #{batch}
               AND is_deleted = 0
             ORDER BY id ASC
            """)
    List<ExperimentRun> selectByBatch(@Param("batch") String batch);
}
