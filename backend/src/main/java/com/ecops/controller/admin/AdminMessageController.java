package com.ecops.controller.admin;

import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.AdminMessageRequest;
import com.ecops.dto.AdminMessageVO;
import com.ecops.dto.UserVO;
import com.ecops.service.AdminMessageService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 后台手动发消息接口（仅 ADMIN / OPERATOR，由 Sa-Token 路径角色拦截）。
 */
@RestController
@RequestMapping("/api/admin/messages")
public class AdminMessageController {

    private final AdminMessageService adminMessageService;

    public AdminMessageController(AdminMessageService adminMessageService) {
        this.adminMessageService = adminMessageService;
    }

    /**
     * 可定向选择的普通用户（USER 角色，启用）。
     */
    @GetMapping("/recipients")
    public Result<List<UserVO>> recipients() {
        return Result.success(adminMessageService.listRecipients());
    }

    /**
     * 手动发送消息：指定 userIds 或 sendToAllUsers=true；返回发送条数。
     */
    @PostMapping
    public Result<Integer> send(@RequestBody AdminMessageRequest request) {
        return Result.success(adminMessageService.sendMessage(request));
    }

    /**
     * 后台手动发送记录分页。
     */
    @GetMapping
    public Result<PageResult<AdminMessageVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize) {
        return Result.success(adminMessageService.pageManualMessages(pageNum, pageSize));
    }
}
