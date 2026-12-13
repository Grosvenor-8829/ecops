package com.ecops.controller.agent;

import com.ecops.common.result.Result;
import com.ecops.dto.ApprovalRequest;
import com.ecops.dto.ApprovalVO;
import com.ecops.service.agent.ApprovalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Agent 审批接口。
 */
@RestController
@RequestMapping("/api/agent")
public class ApprovalController {

    private final ApprovalService approvalService;

    public ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    /**
     * 审批任务动作：APPROVED 执行，REJECTED 拒绝。
     * <p>非法状态流转返回 HTTP 409 与 ILLEGAL_STATE_TRANSITION。</p>
     */
    @PostMapping("/tasks/{id}/approve")
    public Result<ApprovalVO> approve(@PathVariable Long id,
                                      @RequestBody ApprovalRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return Result.success(approvalService.approve(id, request.getActionId(), request.getResult()));
    }

    /**
     * 审批列表，支持按状态过滤（如 PENDING）。
     */
    @GetMapping("/approvals")
    public Result<List<ApprovalVO>> list(@RequestParam(required = false) String status) {
        return Result.success(approvalService.list(status));
    }
}
