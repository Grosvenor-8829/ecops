package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.entity.OrderAnomaly;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 订单异常记录 Mapper。
 */
public interface OrderAnomalyMapper extends BaseMapper<OrderAnomaly> {

    /**
     * 按当前状态条件更新异常处理状态（原子状态流转），返回受影响行数。
     */
    @Update("""
            UPDATE order_anomaly
               SET status = #{toStatus},
                   updated_at = NOW()
             WHERE id = #{id}
               AND status = #{fromStatus}
               AND is_deleted = 0
            """)
    int compareAndSetStatus(@Param("id") Long id,
                            @Param("fromStatus") Integer fromStatus,
                            @Param("toStatus") Integer toStatus);
}
