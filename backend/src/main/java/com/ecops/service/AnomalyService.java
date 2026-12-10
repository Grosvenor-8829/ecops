package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.result.PageResult;
import com.ecops.dto.AnomalyVO;
import com.ecops.entity.OrderAnomaly;
import com.ecops.mapper.OrderAnomalyMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 异常记录查询服务。
 */
@Service
public class AnomalyService {

    private static final long MAX_PAGE_SIZE = 100L;

    private final OrderAnomalyMapper orderAnomalyMapper;

    public AnomalyService(OrderAnomalyMapper orderAnomalyMapper) {
        this.orderAnomalyMapper = orderAnomalyMapper;
    }

    /**
     * 分页查询异常记录，支持按处理状态筛选。
     *
     * @param pageNum  页码，从 1 开始
     * @param pageSize 每页条数
     * @param status   处理状态，可选
     */
    public PageResult<AnomalyVO> pageAnomalies(long pageNum, long pageSize, Integer status) {
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);

        Page<OrderAnomaly> page = new Page<>(safePageNum, safePageSize);
        LambdaQueryWrapper<OrderAnomaly> wrapper = new LambdaQueryWrapper<OrderAnomaly>()
                .eq(OrderAnomaly::getIsDeleted, 0)
                .eq(status != null, OrderAnomaly::getStatus, status)
                .orderByDesc(OrderAnomaly::getDetectTime)
                .orderByDesc(OrderAnomaly::getId);

        Page<OrderAnomaly> result = orderAnomalyMapper.selectPage(page, wrapper);
        List<AnomalyVO> records = result.getRecords().stream()
                .map(this::toVO)
                .toList();
        return new PageResult<>(records, result.getTotal(), result.getCurrent(), result.getSize());
    }

    private AnomalyVO toVO(OrderAnomaly anomaly) {
        AnomalyVO vo = new AnomalyVO();
        vo.setAnomalyId(anomaly.getId());
        vo.setOrderNo(anomaly.getOrderNo());
        vo.setAnomalyType(anomaly.getAnomalyType());
        vo.setDetectTime(anomaly.getDetectTime());
        vo.setStatus(anomaly.getStatus());
        return vo;
    }
}
