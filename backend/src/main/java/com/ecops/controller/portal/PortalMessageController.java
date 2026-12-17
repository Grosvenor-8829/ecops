package com.ecops.controller.portal;

import cn.dev33.satoken.stp.StpUtil;
import com.ecops.common.result.PageResult;
import com.ecops.common.result.Result;
import com.ecops.dto.MessageUnreadVO;
import com.ecops.dto.MessageVO;
import com.ecops.service.UserMessageService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 前台消息中心接口（需登录，仅可查看/操作本人消息）。
 */
@RestController
@RequestMapping("/api/portal/messages")
public class PortalMessageController {

    private final UserMessageService userMessageService;

    public PortalMessageController(UserMessageService userMessageService) {
        this.userMessageService = userMessageService;
    }

    /**
     * 当前用户消息分页，category 可选：ORDER / COUPON / SYSTEM（不传或 ALL 为全部）。
     */
    @GetMapping
    public Result<PageResult<MessageVO>> page(
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "10") long pageSize,
            @RequestParam(required = false) String category) {
        return Result.success(userMessageService.pageMessages(
                currentUserId(), pageNum, pageSize, category));
    }

    /**
     * 当前用户未读消息统计。
     */
    @GetMapping("/unread-count")
    public Result<MessageUnreadVO> unreadCount() {
        return Result.success(userMessageService.unreadCount(currentUserId()));
    }

    /**
     * 标记单条消息已读。
     */
    @PutMapping("/{id}/read")
    public Result<Void> markRead(@PathVariable Long id) {
        userMessageService.markRead(currentUserId(), id);
        return Result.success();
    }

    /**
     * 当前用户全部消息标记已读。
     */
    @PutMapping("/read-all")
    public Result<Integer> markAllRead() {
        return Result.success(userMessageService.markAllRead(currentUserId()));
    }

    private Long currentUserId() {
        return StpUtil.getLoginIdAsLong();
    }
}
