package com.ecops.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.exception.ResourceNotFoundException;
import com.ecops.common.result.PageResult;
import com.ecops.dto.MessageUnreadVO;
import com.ecops.dto.MessageVO;
import com.ecops.entity.UserMessage;
import com.ecops.mapper.UserMessageMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 用户消息服务：业务写入消息、分页查询、未读数、已读标记（按登录用户隔离）。
 */
@Service
public class UserMessageService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int TITLE_MAX_LENGTH = 100;
    private static final int CONTENT_MAX_LENGTH = 500;
    private static final int BIZ_TYPE_MAX_LENGTH = 32;
    private static final int BIZ_ID_MAX_LENGTH = 64;
    private static final int TARGET_PATH_MAX_LENGTH = 255;

    private final UserMessageMapper userMessageMapper;

    public UserMessageService(UserMessageMapper userMessageMapper) {
        this.userMessageMapper = userMessageMapper;
    }

    /**
     * 业务写入消息（供下单、支付、发货、取消、异常、发券等流程调用）。
     * <p>title/content 超长会截断到列长度，userId 不合法时直接忽略，避免阻断主业务。</p>
     */
    public void sendMessage(Long userId,
                            String messageType,
                            String title,
                            String content,
                            String bizType,
                            String bizId,
                            String targetPath) {
        if (userId == null || userId <= 0) {
            return;
        }
        UserMessage message = new UserMessage();
        message.setUserId(userId);
        message.setMessageType(normalizeTypeOrDefault(messageType));
        message.setTitle(truncate(title == null || title.isBlank() ? "系统消息" : title.trim(),
                TITLE_MAX_LENGTH));
        message.setContent(truncate(content == null ? "" : content.trim(), CONTENT_MAX_LENGTH));
        message.setBizType(truncateNullable(bizType, BIZ_TYPE_MAX_LENGTH));
        message.setBizId(truncateNullable(bizId, BIZ_ID_MAX_LENGTH));
        message.setTargetPath(truncateNullable(targetPath, TARGET_PATH_MAX_LENGTH));
        message.setIsRead(UserMessage.READ_UNREAD);
        message.setCreatedBy(userId);
        message.setUpdatedBy(userId);
        message.setIsDeleted(0);
        userMessageMapper.insert(message);
    }

    /**
     * 当前用户消息分页：支持全部 / ORDER / COUPON / SYSTEM 筛选，按创建时间倒序。
     */
    public PageResult<MessageVO> pageMessages(Long userId, long pageNum, long pageSize, String category) {
        validateUserId(userId);
        String type = normalizeCategory(category);
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);

        Page<UserMessage> page = userMessageMapper.selectPage(new Page<>(safePageNum, safePageSize),
                new LambdaQueryWrapper<UserMessage>()
                        .eq(UserMessage::getUserId, userId)
                        .eq(UserMessage::getIsDeleted, 0)
                        .eq(type != null, UserMessage::getMessageType, type)
                        .orderByDesc(UserMessage::getCreatedAt)
                        .orderByDesc(UserMessage::getId));
        List<MessageVO> records = page.getRecords().stream().map(this::toVO).toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 当前用户未读消息总数与各分类未读数。
     */
    public MessageUnreadVO unreadCount(Long userId) {
        validateUserId(userId);
        List<UserMessage> unread = userMessageMapper.selectList(new LambdaQueryWrapper<UserMessage>()
                .select(UserMessage::getMessageType)
                .eq(UserMessage::getUserId, userId)
                .eq(UserMessage::getIsDeleted, 0)
                .eq(UserMessage::getIsRead, UserMessage.READ_UNREAD));
        long orderCount = 0;
        long couponCount = 0;
        long systemCount = 0;
        if (unread != null) {
            for (UserMessage message : unread) {
                if (UserMessage.TYPE_ORDER.equals(message.getMessageType())) {
                    orderCount++;
                } else if (UserMessage.TYPE_COUPON.equals(message.getMessageType())) {
                    couponCount++;
                } else if (UserMessage.TYPE_SYSTEM.equals(message.getMessageType())) {
                    systemCount++;
                }
            }
        }
        MessageUnreadVO vo = new MessageUnreadVO();
        vo.setOrderCount(orderCount);
        vo.setCouponCount(couponCount);
        vo.setSystemCount(systemCount);
        vo.setTotal(orderCount + couponCount + systemCount);
        return vo;
    }

    /**
     * 标记单条消息已读（仅本人；已读则幂等返回）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long userId, Long id) {
        validateUserId(userId);
        if (id == null) {
            throw new IllegalArgumentException("消息ID不能为空");
        }
        UserMessage message = userMessageMapper.selectOne(new LambdaQueryWrapper<UserMessage>()
                .eq(UserMessage::getId, id)
                .eq(UserMessage::getUserId, userId)
                .eq(UserMessage::getIsDeleted, 0));
        if (message == null) {
            throw new ResourceNotFoundException("消息不存在：" + id);
        }
        if (Integer.valueOf(UserMessage.READ_READ).equals(message.getIsRead())) {
            return;
        }
        message.setIsRead(UserMessage.READ_READ);
        message.setReadAt(LocalDateTime.now());
        message.setUpdatedBy(userId);
        userMessageMapper.updateById(message);
    }

    /**
     * 当前用户全部未读消息标记已读，返回更新条数。
     */
    @Transactional(rollbackFor = Exception.class)
    public int markAllRead(Long userId) {
        validateUserId(userId);
        return userMessageMapper.update(null, new LambdaUpdateWrapper<UserMessage>()
                .eq(UserMessage::getUserId, userId)
                .eq(UserMessage::getIsDeleted, 0)
                .eq(UserMessage::getIsRead, UserMessage.READ_UNREAD)
                .set(UserMessage::getIsRead, UserMessage.READ_READ)
                .set(UserMessage::getReadAt, LocalDateTime.now())
                .set(UserMessage::getUpdatedBy, userId));
    }

    private void validateUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("用户ID不合法");
        }
    }

    private String normalizeCategory(String category) {
        if (category == null || category.trim().isEmpty()) {
            return null;
        }
        String normalized = category.trim().toUpperCase(Locale.ROOT);
        if ("ALL".equals(normalized)) {
            return null;
        }
        if (!UserMessage.TYPE_ORDER.equals(normalized)
                && !UserMessage.TYPE_COUPON.equals(normalized)
                && !UserMessage.TYPE_SYSTEM.equals(normalized)) {
            throw new IllegalArgumentException("消息类型不合法：" + category);
        }
        return normalized;
    }

    private String normalizeTypeOrDefault(String messageType) {
        if (messageType == null) {
            return UserMessage.TYPE_SYSTEM;
        }
        String normalized = messageType.trim().toUpperCase(Locale.ROOT);
        if (UserMessage.TYPE_ORDER.equals(normalized)
                || UserMessage.TYPE_COUPON.equals(normalized)
                || UserMessage.TYPE_SYSTEM.equals(normalized)) {
            return normalized;
        }
        return UserMessage.TYPE_SYSTEM;
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private String truncateNullable(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return truncate(trimmed, maxLength);
    }

    private MessageVO toVO(UserMessage message) {
        MessageVO vo = new MessageVO();
        vo.setId(message.getId());
        vo.setTitle(message.getTitle());
        vo.setContent(message.getContent());
        vo.setMessageType(message.getMessageType());
        vo.setBizType(message.getBizType());
        vo.setBizId(message.getBizId());
        vo.setTargetPath(message.getTargetPath());
        vo.setIsRead(message.getIsRead());
        vo.setReadAt(message.getReadAt());
        vo.setCreatedAt(message.getCreatedAt());
        return vo;
    }
}
