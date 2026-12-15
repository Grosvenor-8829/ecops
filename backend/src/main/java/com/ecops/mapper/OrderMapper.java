package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.dto.OrderStatusDistributionVO;
import com.ecops.dto.SalesTrendVO;
import com.ecops.entity.Order;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单 Mapper。
 */
public interface OrderMapper extends BaseMapper<Order> {

    /**
     * 统计指定时间范围内各日销售额（仅已支付且未取消订单，按 paid_at 归属日期）。
     */
    @Select("""
            SELECT DATE_FORMAT(paid_at, '%Y-%m-%d') AS `date`,
                   COALESCE(SUM(total_amount), 0) AS amount
              FROM `order`
             WHERE is_deleted = 0
               AND paid_at IS NOT NULL
               AND status NOT IN (10, 50)
               AND paid_at >= #{start}
               AND paid_at < #{end}
             GROUP BY DATE_FORMAT(paid_at, '%Y-%m-%d')
             ORDER BY `date`
            """)
    List<SalesTrendVO> selectSalesTrend(@Param("start") LocalDateTime start,
                                        @Param("end") LocalDateTime end);

    /**
     * 统计各状态订单数（未删除订单）。
     */
    @Select("""
            SELECT status, COUNT(*) AS `count`
              FROM `order`
             WHERE is_deleted = 0
             GROUP BY status
             ORDER BY status
            """)
    List<OrderStatusDistributionVO> selectOrderStatusDistribution();

    /**
     * 按当前状态条件更新订单状态（乐观状态流转），返回受影响行数。
     */
    @Update("""
            UPDATE `order`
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
