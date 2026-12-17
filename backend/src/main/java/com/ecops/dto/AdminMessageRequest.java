package com.ecops.dto;

import java.util.List;

/**
 * 后台手动发送消息请求体。
 */
public class AdminMessageRequest {

    /** 指定接收用户 ID；sendToAllUsers 为 true 时忽略 */
    private List<Long> userIds;
    /** 是否发送给全部启用状态的普通 USER 角色用户 */
    private Boolean sendToAllUsers;
    private String title;
    private String content;
    /** 消息类型：ORDER/COUPON/SYSTEM，未传默认 SYSTEM */
    private String messageType;
    /** 可选跳转路径，如 /portal/orders */
    private String targetPath;

    public List<Long> getUserIds() {
        return userIds;
    }

    public void setUserIds(List<Long> userIds) {
        this.userIds = userIds;
    }

    public Boolean getSendToAllUsers() {
        return sendToAllUsers;
    }

    public void setSendToAllUsers(Boolean sendToAllUsers) {
        this.sendToAllUsers = sendToAllUsers;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getMessageType() {
        return messageType;
    }

    public void setMessageType(String messageType) {
        this.messageType = messageType;
    }

    public String getTargetPath() {
        return targetPath;
    }

    public void setTargetPath(String targetPath) {
        this.targetPath = targetPath;
    }
}
