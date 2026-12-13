package com.ecops.controller.agent;

import com.ecops.common.result.Result;
import com.ecops.dto.ReplayEventVO;
import com.ecops.service.agent.ReplayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 快照事件回放接口。
 */
@RestController
@RequestMapping("/api/agent/tasks")
public class ReplayController {

    private final ReplayService replayService;

    public ReplayController(ReplayService replayService) {
        this.replayService = replayService;
    }

    /**
     * 按任务 ID 查询回放事件列表，按事件发生顺序升序返回。
     */
    @GetMapping("/{id}/replay")
    public Result<List<ReplayEventVO>> replay(@PathVariable Long id) {
        return Result.success(replayService.listEvents(id));
    }
}
