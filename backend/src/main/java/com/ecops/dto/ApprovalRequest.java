package com.ecops.dto;

/**
 * 审批请求体。
 * <p>示例：{@code {"actionId":"xxx","result":"APPROVED"}}。</p>
 */
public class ApprovalRequest {

    /** 审批动作唯一标识 */
    private String actionId;

    /** 审批结论：APPROVED / REJECTED */
    private String result;

    public String getActionId() {
        return actionId;
    }

    public void setActionId(String actionId) {
        this.actionId = actionId;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }
}
