package com.ecops.dto;

/**
 * T5 运营诊断请求体，示例：{@code {"goal":"提升数码品类销量","scope":"数码影音"}}。
 */
public class OperationDiagnosisRequest {

    /** 运营目标 */
    private String goal;

    /** 诊断范围，可选，空表示全店 */
    private String scope;

    public String getGoal() {
        return goal;
    }

    public void setGoal(String goal) {
        this.goal = goal;
    }

    public String getScope() {
        return scope;
    }

    public void setScope(String scope) {
        this.scope = scope;
    }
}
