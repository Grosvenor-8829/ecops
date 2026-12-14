package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.dto.StockVO;
import com.ecops.entity.Stock;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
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

    /**
     * 后台人工调整库存：可用库存加减，乐观锁校验版本，调整后库存不得为负。
     */
    @Update("""
            UPDATE stock
               SET available_qty = available_qty + #{delta},
                   version = version + 1,
                   updated_at = NOW()
             WHERE id = #{id}
               AND version = #{version}
               AND is_deleted = 0
               AND available_qty + #{delta} >= 0
            """)
    int adjustStock(@Param("id") Long id,
                    @Param("delta") Integer delta,
                    @Param("version") Integer version);

    /**
     * 分页查询库存列表（关联未删除 SKU 与 SPU），支持 SKU 与低库存筛选。
     */
    @Select("""
            <script>
            SELECT s.id, s.sku_id, k.spu_id, p.spu_name, k.sku_code, k.sku_name, k.spec_name,
                   s.available_qty, s.locked_qty, s.version, s.updated_at
              FROM stock s
              JOIN sku k ON k.id = s.sku_id AND k.is_deleted = 0
              LEFT JOIN spu p ON p.id = k.spu_id
             WHERE s.is_deleted = 0
               <if test="skuId != null">
                 AND s.sku_id = #{skuId}
               </if>
               <if test="lowStock != null and lowStock">
                 AND s.available_qty &lt;= #{threshold}
               </if>
               <if test="lowStock != null and !lowStock">
                 AND s.available_qty &gt; #{threshold}
               </if>
             ORDER BY s.available_qty ASC, s.sku_id ASC
            </script>
            """)
    Page<StockVO> selectStockPage(Page<StockVO> page,
                                  @Param("skuId") Long skuId,
                                  @Param("lowStock") Boolean lowStock,
                                  @Param("threshold") Integer threshold);
}
