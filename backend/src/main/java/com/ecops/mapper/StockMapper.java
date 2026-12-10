package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.entity.Stock;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 库存 Mapper。
 * <p>三阶段更新均带 {@code version} 条件，实现乐观锁；返回受影响行数。</p>
 */
public interface StockMapper extends BaseMapper<Stock> {

    /**
     * 下单预占：可用库存减少，预占库存增加。
     */
    @Update("""
            UPDATE stock
               SET available_qty = available_qty - #{quantity},
                   locked_qty = locked_qty + #{quantity},
                   version = version + 1,
                   updated_at = NOW()
             WHERE id = #{id}
               AND version = #{version}
               AND is_deleted = 0
               AND available_qty >= #{quantity}
            """)
    int lockStock(@Param("id") Long id,
                  @Param("quantity") Integer quantity,
                  @Param("version") Integer version);

    /**
     * 支付成功扣减：预占库存减少，可用库存不变。
     */
    @Update("""
            UPDATE stock
               SET locked_qty = locked_qty - #{quantity},
                   version = version + 1,
                   updated_at = NOW()
             WHERE id = #{id}
               AND version = #{version}
               AND is_deleted = 0
               AND locked_qty >= #{quantity}
            """)
    int deductStock(@Param("id") Long id,
                    @Param("quantity") Integer quantity,
                    @Param("version") Integer version);

    /**
     * 支付失败/超时释放：预占库存减少，可用库存增加。
     */
    @Update("""
            UPDATE stock
               SET available_qty = available_qty + #{quantity},
                   locked_qty = locked_qty - #{quantity},
                   version = version + 1,
                   updated_at = NOW()
             WHERE id = #{id}
               AND version = #{version}
               AND is_deleted = 0
               AND locked_qty >= #{quantity}
            """)
    int releaseStock(@Param("id") Long id,
                     @Param("quantity") Integer quantity,
                     @Param("version") Integer version);
}
