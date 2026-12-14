package com.ecops.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ecops.entity.CouponTemplate;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 优惠券模板 Mapper。
 */
public interface CouponTemplateMapper extends BaseMapper<CouponTemplate> {

    /**
     * 原子增加已发行数量：仅启用、未删除且未超发时成功，返回受影响行数。
     */
    @Update("""
            UPDATE coupon_template
               SET issued_qty = issued_qty + 1,
                   updated_at = NOW()
             WHERE id = #{id}
               AND is_deleted = 0
               AND status = 1
               AND issued_qty < total_qty
            """)
    int incrementIssuedQty(@Param("id") Long id);
}
