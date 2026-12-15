package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.common.result.PageResult;
import com.ecops.dto.AnomalyDetailVO;
import com.ecops.dto.AnomalyVO;
import com.ecops.dto.OrderVO;
import com.ecops.entity.Order;
import com.ecops.entity.OrderAnomaly;
import com.ecops.mapper.OrderAnomalyMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.service.agent.AgentContext;
import com.ecops.service.agent.AgentTaskService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 异常记录查询与管理服务：分页、详情聚合、发起 Agent 任务。
 */
@Service
public class AnomalyService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int STATUS_UNHANDLED = 0;
    private static final int STATUS_HANDLING = 1;

    private final OrderAnomalyMapper orderAnomalyMapper;
    private final OrderMapper orderMapper;
    private final AgentTaskService agentTaskService;

    public AnomalyService(OrderAnomalyMapper orderAnomalyMapper,
                          OrderMapper orderMapper,
                          AgentTaskService agentTaskService) {
        this.orderAnomalyMapper = orderAnomalyMapper;
        this.orderMapper = orderMapper;
        this.agentTaskService = agentTaskService;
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

    /**
     * 异常详情：异常信息、订单摘要、关联 Agent 任务。
     */
    public AnomalyDetailVO getAnomalyDetail(Long id) {
        OrderAnomaly anomaly = requireAnomaly(id);
        AnomalyDetailVO detail = new AnomalyDetailVO();
        detail.setAnomalyId(anomaly.getId());
        detail.setOrderNo(anomaly.getOrderNo());
        detail.setAnomalyType(anomaly.getAnomalyType());
        detail.setDetectTime(anomaly.getDetectTime());
        detail.setStatus(anomaly.getStatus());
        detail.setCreatedAt(anomaly.getCreatedAt());
        detail.setUpdatedAt(anomaly.getUpdatedAt());

        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, anomaly.getOrderNo())
                .eq(Order::getIsDeleted, 0));
        detail.setOrder(order == null ? null : toOrderVO(order));
        detail.setRelatedTasks(agentTaskService.listRelatedTasks(
                anomaly.getOrderNo(), anomaly.getAnomalyType()));
        return detail;
    }

    /**
     * 按异常类型发起 Agent 任务：仅未处理异常可发起，状态 0→1，返回 taskId。
     * <p>先原子推进异常状态再复用现有 {@link AgentTaskService#create} 触发异步编排，
     * 避免在数据库事务提交前启动异步任务。</p>
     */
    public Long createAgentTask(Long id) {
        OrderAnomaly anomaly = requireAnomaly(id);
        if (!Integer.valueOf(STATUS_UNHANDLED).equals(anomaly.getStatus())) {
            throw new IllegalArgumentException("仅未处理异常可发起 Agent 任务，当前状态："
                    + anomalyStatusName(anomaly.getStatus()));
        }
        int updated = orderAnomalyMapper.compareAndSetStatus(
                id, STATUS_UNHANDLED, STATUS_HANDLING);
        if (updated != 1) {
            OrderAnomaly latest = orderAnomalyMapper.selectById(id);
            throw new IllegalArgumentException("仅未处理异常可发起 Agent 任务，当前状态："
                    + anomalyStatusName(latest == null ? null : latest.getStatus()));
        }
        try {
            return agentTaskService.create(new AgentContext(
                    anomaly.getOrderNo(), anomaly.getAnomalyType()));
        } catch (RuntimeException e) {
            // 任务创建失败时回滚异常状态，便于重试
            orderAnomalyMapper.compareAndSetStatus(id, STATUS_HANDLING, STATUS_UNHANDLED);
            throw e;
        }
    }

    private OrderAnomaly requireAnomaly(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("异常ID不能为空");
        }
        OrderAnomaly anomaly = orderAnomalyMapper.selectById(id);
        if (anomaly == null || Integer.valueOf(1).equals(anomaly.getIsDeleted())) {
            throw new ResourceNotFoundException("异常记录不存在：" + id);
        }
        return anomaly;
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

    private OrderVO toOrderVO(Order order) {
        OrderVO vo = new OrderVO();
        vo.setId(order.getId());
        vo.setOrderNo(order.getOrderNo());
        vo.setUserId(order.getUserId());
        vo.setTotalAmount(order.getTotalAmount());
        vo.setStatus(order.getStatus());
        vo.setStatusName(orderStatusName(order.getStatus()));
        vo.setPaidAt(order.getPaidAt());
        vo.setReceiverName(order.getReceiverName());
        vo.setReceiverPhone(order.getReceiverPhone());
        vo.setReceiverAddress(order.getReceiverAddress());
        vo.setCreatedAt(order.getCreatedAt());
        vo.setUpdatedAt(order.getUpdatedAt());
        return vo;
    }

    private String orderStatusName(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case Order.STATUS_WAIT_PAY -> "待支付";
            case Order.STATUS_PAID_NOT_SHIPPED -> "已支付待发货";
            case Order.STATUS_SHIPPED -> "已发货";
            case Order.STATUS_COMPLETED -> "已完成";
            case Order.STATUS_CANCELLED -> "已取消";
            case Order.STATUS_ANOMALY -> "异常";
            default -> "未知";
        };
    }

    private String anomalyStatusName(Integer status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case OrderAnomaly.STATUS_UNHANDLED -> "未处理";
            case OrderAnomaly.STATUS_HANDLING -> "处理中";
            case OrderAnomaly.STATUS_RESOLVED -> "已解决";
            default -> "未知";
        };
    }
}
