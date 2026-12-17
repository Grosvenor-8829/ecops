package com.ecops.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ecops.common.result.PageResult;
import com.ecops.dto.AdminMessageRequest;
import com.ecops.dto.AdminMessageVO;
import com.ecops.dto.UserVO;
import com.ecops.entity.OperationLog;
import com.ecops.entity.SysRole;
import com.ecops.entity.SysUser;
import com.ecops.entity.UserMessage;
import com.ecops.mapper.OperationLogMapper;
import com.ecops.mapper.SysRoleMapper;
import com.ecops.mapper.SysUserMapper;
import com.ecops.mapper.UserMessageMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 后台手动发消息服务：仅 ADMIN / OPERATOR 可用，写入 user_message 并记录操作日志。
 */
@Service
public class AdminMessageService {

    private static final long MAX_PAGE_SIZE = 100L;
    private static final int MAX_RECIPIENTS = 500;
    private static final int TITLE_MAX_LENGTH = 100;
    private static final int CONTENT_MAX_LENGTH = 500;
    private static final int TARGET_PATH_MAX_LENGTH = 255;
    private static final String BIZ_TYPE_MANUAL = "MANUAL";

    private final UserMessageMapper userMessageMapper;
    private final UserMessageService userMessageService;
    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final OperationLogMapper operationLogMapper;

    public AdminMessageService(UserMessageMapper userMessageMapper,
                               UserMessageService userMessageService,
                               SysUserMapper sysUserMapper,
                               SysRoleMapper sysRoleMapper,
                               OperationLogMapper operationLogMapper) {
        this.userMessageMapper = userMessageMapper;
        this.userMessageService = userMessageService;
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.operationLogMapper = operationLogMapper;
    }

    /**
     * 可作为定向接收人的启用普通用户列表（USER 角色）。
     */
    public List<UserVO> listRecipients() {
        SysRole userRole = sysRoleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, SysRole.ROLE_USER)
                .eq(SysRole::getIsDeleted, 0));
        if (userRole == null) {
            return List.of();
        }
        List<SysUser> users = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRoleId, userRole.getId())
                .eq(SysUser::getIsDeleted, 0)
                .eq(SysUser::getIsEnabled, 1)
                .orderByAsc(SysUser::getId));
        if (users == null || users.isEmpty()) {
            return List.of();
        }
        List<UserVO> result = new ArrayList<>(users.size());
        for (SysUser user : users) {
            UserVO vo = new UserVO();
            vo.setId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setNickname(user.getNickname());
            vo.setPhone(user.getPhone());
            vo.setEmail(user.getEmail());
            vo.setRoleId(user.getRoleId());
            vo.setRoleCode(userRole.getRoleCode());
            vo.setRoleName(userRole.getRoleName());
            vo.setIsEnabled(user.getIsEnabled());
            vo.setCreatedAt(user.getCreatedAt());
            vo.setUpdatedAt(user.getUpdatedAt());
            result.add(vo);
        }
        return result;
    }

    /**
     * 发送消息：可定向指定用户，或发送给全部启用普通用户；返回实际发送条数。
     */
    @Transactional(rollbackFor = Exception.class)
    public int sendMessage(AdminMessageRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String title = requireText(request.getTitle(), TITLE_MAX_LENGTH, "消息标题");
        String content = requireText(request.getContent(), CONTENT_MAX_LENGTH, "消息内容");
        String messageType = normalizeType(request.getMessageType());
        String targetPath = normalizeTargetPath(request.getTargetPath());

        boolean sendToAll = Boolean.TRUE.equals(request.getSendToAllUsers());
        List<Long> recipientIds = sendToAll
                ? listAllUserRoleIds()
                : validateUserIds(request.getUserIds());
        if (recipientIds.isEmpty()) {
            throw new IllegalArgumentException(sendToAll
                    ? "没有可接收消息的启用普通用户" : "请选择接收用户");
        }
        if (recipientIds.size() > MAX_RECIPIENTS) {
            throw new IllegalArgumentException("单次发送用户数不能超过" + MAX_RECIPIENTS);
        }
        validateRecipientsActive(recipientIds);

        Long operatorId = currentOperatorId();
        String bizId = operatorId == null ? "ADMIN" : String.valueOf(operatorId);
        for (Long userId : recipientIds) {
            userMessageService.sendMessage(userId, messageType, title, content,
                    BIZ_TYPE_MANUAL, bizId, targetPath);
        }
        String recipientSummary = sendToAll
                ? "ALL_USER(" + recipientIds.size() + ")"
                : recipientIds.toString();
        saveOperationLog("SEND", sendToAll ? "ALL_USER" : String.join(",", recipientIds.stream()
                        .map(String::valueOf).toList()),
                "后台发送消息 title=" + title
                        + ", type=" + messageType
                        + ", recipients=" + recipientSummary
                        + ", targetPath=" + (targetPath == null ? "-" : targetPath));
        return recipientIds.size();
    }

    /**
     * 后台手动发送记录分页（仅 biz_type=MANUAL），按发送时间倒序。
     */
    public PageResult<AdminMessageVO> pageManualMessages(long pageNum, long pageSize) {
        long safePageNum = Math.max(pageNum, 1L);
        long safePageSize = Math.min(Math.max(pageSize, 1L), MAX_PAGE_SIZE);
        Page<UserMessage> page = userMessageMapper.selectPage(new Page<>(safePageNum, safePageSize),
                new LambdaQueryWrapper<UserMessage>()
                        .eq(UserMessage::getBizType, BIZ_TYPE_MANUAL)
                        .eq(UserMessage::getIsDeleted, 0)
                        .orderByDesc(UserMessage::getCreatedAt)
                        .orderByDesc(UserMessage::getId));
        List<UserMessage> records = page.getRecords();
        Map<Long, SysUser> userMap = loadUsers(records);
        List<AdminMessageVO> result = records.stream()
                .map(message -> toVO(message, userMap.get(message.getUserId())))
                .toList();
        return new PageResult<>(result, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private List<Long> listAllUserRoleIds() {
        SysRole userRole = sysRoleMapper.selectOne(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getRoleCode, SysRole.ROLE_USER)
                .eq(SysRole::getIsDeleted, 0));
        if (userRole == null) {
            return List.of();
        }
        List<SysUser> users = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRoleId, userRole.getId())
                .eq(SysUser::getIsDeleted, 0)
                .eq(SysUser::getIsEnabled, 1)
                .orderByAsc(SysUser::getId));
        if (users == null) {
            return List.of();
        }
        return users.stream().map(SysUser::getId).toList();
    }

    private List<Long> validateUserIds(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        Set<Long> distinct = new LinkedHashSet<>();
        for (Long id : userIds) {
            if (id == null || id <= 0) {
                throw new IllegalArgumentException("接收用户ID不合法");
            }
            distinct.add(id);
        }
        return new ArrayList<>(distinct);
    }

    private void validateRecipientsActive(List<Long> recipientIds) {
        List<SysUser> users = sysUserMapper.selectBatchIds(recipientIds);
        Map<Long, SysUser> userMap = new HashMap<>();
        if (users != null) {
            for (SysUser user : users) {
                userMap.put(user.getId(), user);
            }
        }
        for (Long id : recipientIds) {
            SysUser user = userMap.get(id);
            if (user == null || Integer.valueOf(1).equals(user.getIsDeleted())) {
                throw new IllegalArgumentException("接收用户不存在：" + id);
            }
            if (!Integer.valueOf(1).equals(user.getIsEnabled())) {
                throw new IllegalArgumentException("接收用户已禁用：" + id);
            }
        }
    }

    private Map<Long, SysUser> loadUsers(List<UserMessage> messages) {
        Set<Long> userIds = new LinkedHashSet<>();
        for (UserMessage message : messages) {
            if (message.getUserId() != null) {
                userIds.add(message.getUserId());
            }
        }
        Map<Long, SysUser> map = new HashMap<>();
        if (userIds.isEmpty()) {
            return map;
        }
        List<SysUser> users = sysUserMapper.selectBatchIds(userIds);
        if (users != null) {
            for (SysUser user : users) {
                map.put(user.getId(), user);
            }
        }
        return map;
    }

    private String requireText(String value, int maxLength, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(label + "长度不能超过" + maxLength);
        }
        return trimmed;
    }

    private String normalizeType(String messageType) {
        if (messageType == null || messageType.trim().isEmpty()) {
            return UserMessage.TYPE_SYSTEM;
        }
        String normalized = messageType.trim().toUpperCase(Locale.ROOT);
        if (!UserMessage.TYPE_ORDER.equals(normalized)
                && !UserMessage.TYPE_COUPON.equals(normalized)
                && !UserMessage.TYPE_SYSTEM.equals(normalized)) {
            throw new IllegalArgumentException("消息类型不合法：" + messageType);
        }
        return normalized;
    }

    private String normalizeTargetPath(String targetPath) {
        if (targetPath == null || targetPath.trim().isEmpty()) {
            return null;
        }
        String trimmed = targetPath.trim();
        if (!trimmed.startsWith("/")) {
            throw new IllegalArgumentException("跳转路径需以 / 开头");
        }
        if (trimmed.length() > TARGET_PATH_MAX_LENGTH) {
            throw new IllegalArgumentException("跳转路径长度不能超过" + TARGET_PATH_MAX_LENGTH);
        }
        return trimmed;
    }

    private Long currentOperatorId() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 无登录上下文时返回 null
        }
        return null;
    }

    private void saveOperationLog(String action, String bizId, String detail) {
        OperationLog log = new OperationLog();
        log.setModule("MESSAGE");
        log.setAction(action);
        log.setBizId(bizId.length() > 64 ? bizId.substring(0, 64) : bizId);
        log.setDetail(detail);
        fillOperatorAndIp(log);
        operationLogMapper.insert(log);
    }

    private void fillOperatorAndIp(OperationLog log) {
        try {
            if (StpUtil.isLogin()) {
                Object loginId = StpUtil.getLoginId();
                if (loginId != null) {
                    String text = String.valueOf(loginId);
                    log.setUsername(text);
                    try {
                        log.setUserId(Long.valueOf(text));
                    } catch (NumberFormatException ignored) {
                        // 非数字登录标识仅记录用户名
                    }
                }
            }
        } catch (Exception ignored) {
            // 无登录上下文时仅记录业务操作日志
        }
        try {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes != null) {
                HttpServletRequest request = attributes.getRequest();
                log.setIp(request.getRemoteAddr());
            }
        } catch (Exception ignored) {
            // 获取请求IP失败不影响发送
        }
    }

    private AdminMessageVO toVO(UserMessage message, SysUser user) {
        AdminMessageVO vo = new AdminMessageVO();
        vo.setId(message.getId());
        vo.setUserId(message.getUserId());
        if (user != null) {
            vo.setUsername(user.getUsername());
            vo.setNickname(user.getNickname());
        }
        vo.setTitle(message.getTitle());
        vo.setContent(message.getContent());
        vo.setMessageType(message.getMessageType());
        vo.setTargetPath(message.getTargetPath());
        vo.setIsRead(message.getIsRead());
        vo.setReadAt(message.getReadAt());
        vo.setCreatedAt(message.getCreatedAt());
        return vo;
    }
}
