package com.ecops.service.agent;

import com.ecops.dto.ReplayEventVO;
import com.ecops.entity.AgentTask;
import com.ecops.entity.RunSnapshotEvent;
import com.ecops.mapper.AgentTaskMapper;
import com.ecops.mapper.RunSnapshotEventMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 快照事件回放服务。
 * <p>按 {@code run_snapshot_event.id} 升序返回任务的全部事件，id 即天然回放序号。</p>
 */
@Service
public class ReplayService {

    private final RunSnapshotEventMapper runSnapshotEventMapper;
    private final AgentTaskMapper agentTaskMapper;

    public ReplayService(RunSnapshotEventMapper runSnapshotEventMapper,
                         AgentTaskMapper agentTaskMapper) {
        this.runSnapshotEventMapper = runSnapshotEventMapper;
        this.agentTaskMapper = agentTaskMapper;
    }

    /**
     * 查询指定任务的快照事件列表，按发生顺序升序排列。
     * <p>任务不存在时抛出参数异常；任务存在但无事件时返回空列表。</p>
     */
    public List<ReplayEventVO> listEvents(Long taskId) {
        if (taskId == null) {
            throw new IllegalArgumentException("taskId 不能为空");
        }
        AgentTask task = agentTaskMapper.selectById(taskId);
        if (task == null) {
            throw new IllegalArgumentException("任务不存在: " + taskId);
        }
        return runSnapshotEventMapper.selectByTaskIdOrderById(taskId).stream()
                .map(this::toVO)
                .toList();
    }

    private ReplayEventVO toVO(RunSnapshotEvent event) {
        ReplayEventVO vo = new ReplayEventVO();
        vo.setId(event.getId());
        vo.setSnapshotId(event.getSnapshotId());
        vo.setTaskId(event.getTaskId());
        vo.setEventType(event.getEventType());
        vo.setPayload(event.getPayload());
        vo.setCreatedAt(event.getCreatedAt());
        return vo;
    }
}
