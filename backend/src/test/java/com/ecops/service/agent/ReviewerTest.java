package com.ecops.service.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reviewer 单元测试。
 */
class ReviewerTest {

    private Reviewer reviewer;

    @BeforeEach
    void setUp() {
        reviewer = new Reviewer(new ObjectMapper());
    }

    @Test
    void shouldSelectSingleValidAction() {
        ReviewResult result = reviewer.review(context("E4"),
                List.of(result("CHANGE_ADDRESS")), false);

        assertEquals("SUCCESS", result.status());
        assertEquals("CHANGE_ADDRESS", result.selectedAction());
        assertFalse(result.approvalRequired());
        assertEquals(ReviewResult.CONFLICT_NONE, result.conflictType());
        assertFalse(result.plan().isBlank());
        assertTrue(result.plan().contains("最终动作：CHANGE_ADDRESS"));
    }

    @Test
    void shouldPreferBlockActionForFundSafety() {
        ReviewResult result = reviewer.review(context("E5"), List.of(
                result("TRANSFER_STOCK"),
                result("BLOCK_ACTION")), false);

        assertEquals("BLOCK_ACTION", result.selectedAction());
        assertTrue(result.approvalRequired());
        assertEquals("FUND_SAFETY", result.conflictType());
        assertTrue(result.rule().contains("资金安全"));
    }

    @Test
    void shouldPreferTransferStockOverRefund() {
        ReviewResult result = reviewer.review(context("E1"), List.of(
                result("REFUND_MONEY"),
                result("TRANSFER_STOCK")), false);

        assertEquals("TRANSFER_STOCK", result.selectedAction());
        assertTrue(result.approvalRequired());
        assertEquals("STOCK_VS_REFUND", result.conflictType());
        assertTrue(result.rule().contains("调拨优先于退款"));
    }

    @Test
    void shouldPreferResendOverCancel() {
        ReviewResult result = reviewer.review(context("E2"), List.of(
                result("CANCEL_ORDER"),
                result("RESEND")), false);

        assertEquals("RESEND", result.selectedAction());
        assertEquals("RESEND_VS_CANCEL", result.conflictType());
        assertTrue(result.approvalRequired());
    }

    @Test
    void shouldRequireApprovalForSingleStockAction() {
        ReviewResult result = reviewer.review(context("E1"),
                List.of(result("TRANSFER_STOCK")), false);

        assertEquals("TRANSFER_STOCK", result.selectedAction());
        assertTrue(result.approvalRequired());
        assertEquals(ReviewResult.CONFLICT_NONE, result.conflictType());
    }

    @Test
    void shouldApplyFundSafetyRuleBeforeStockRefundRule() {
        ReviewResult result = reviewer.review(context("E1"), List.of(
                result("TRANSFER_STOCK"),
                result("REFUND_MONEY"),
                result("BLOCK_ACTION")), false);

        assertEquals("BLOCK_ACTION", result.selectedAction());
        assertEquals("FUND_SAFETY", result.conflictType());
        assertTrue(result.approvalRequired());
    }

    @Test
    void shouldNotLetCouponOverrideBlockAction() {
        ReviewResult result = reviewer.review(context("E1"), List.of(
                result("ISSUE_COUPON"),
                result("BLOCK_ACTION")), false);

        assertEquals("BLOCK_ACTION", result.selectedAction());
    }

    @Test
    void shouldIgnoreDegradedResults() {
        ReviewResult result = reviewer.review(context("E1"), List.of(
                AgentResult.fallback("LLM解析失败", "bad"),
                result("TRANSFER_STOCK")), false);

        assertEquals("SUCCESS", result.status());
        assertEquals("TRANSFER_STOCK", result.selectedAction());
        assertTrue(result.plan().contains("[DEGRADED]"));
    }

    @Test
    void shouldReturnPendingManualWhenAllDegraded() {
        ReviewResult result = reviewer.review(context("E1"), List.of(
                AgentResult.fallback("LLM解析失败", "bad1"),
                AgentResult.fallback("Agent 执行超时", null)), false);

        assertEquals("PENDING_MANUAL", result.status());
        assertNull(result.selectedAction());
        assertTrue(result.plan().contains("PENDING_MANUAL"));
        assertTrue(result.plan().contains("需人工介入"));
    }

    @Test
    void shouldReturnPendingManualWhenPlannerRequiresManual() {
        ReviewResult result = reviewer.review(context("E9"),
                List.of(result("TRANSFER_STOCK")), true);

        assertEquals("PENDING_MANUAL", result.status());
        assertTrue(result.plan().contains("Planner 未识别异常类型"));
    }

    @Test
    void shouldRequireApprovalForIssueCoupon() {
        ReviewResult result = reviewer.review(context("E1"), List.of(result("ISSUE_COUPON")), false);

        assertEquals("ISSUE_COUPON", result.selectedAction());
        assertTrue(result.approvalRequired());
    }

    @Test
    void shouldRequireApprovalForReplenishStock() {
        ReviewResult result = reviewer.review(context("E1"), List.of(result("REPLENISH_STOCK")), false);

        assertEquals("REPLENISH_STOCK", result.selectedAction());
        assertTrue(result.approvalRequired());
    }

    @Test
    void shouldNotRequireApprovalForReplyUser() {
        ReviewResult result = reviewer.review(context("E1"), List.of(result("REPLY_USER")), false);

        assertEquals("REPLY_USER", result.selectedAction());
        assertFalse(result.approvalRequired());
    }

    @Test
    void shouldSelectIssueCouponOverReplyUserWithoutCouponFallbackConflict() {
        ReviewResult result = reviewer.review(context("E1"),
                List.of(result("ISSUE_COUPON"), result("REPLY_USER")), false);

        assertEquals("ISSUE_COUPON", result.selectedAction());
        assertTrue(result.approvalRequired());
        assertEquals(ReviewResult.CONFLICT_NONE, result.conflictType());
    }

    @Test
    void shouldNotLetProductOpsSuggestionsOverrideApprovalActions() {
        ReviewResult result = reviewer.review(context("E1"), List.of(
                result("SUGGEST_PRICE"),
                result("GENERATE_COPY"),
                result("REFUND_MONEY")), false);

        assertEquals("REFUND_MONEY", result.selectedAction());
        assertTrue(result.approvalRequired());
    }

    @Test
    void shouldSelectProductOpsSuggestionForOperationDiagnosisWithoutApproval() {
        ReviewResult result = reviewer.review(
                AgentContext.operationDiagnosis("提升数码品类销量", "数码影音"),
                List.of(result("SUGGEST_PRICE"), result("ISSUE_COUPON"), result("CANCEL_ORDER")),
                false);

        assertEquals("SUCCESS", result.status());
        assertEquals("SUGGEST_PRICE", result.selectedAction());
        assertFalse(result.approvalRequired());
        assertTrue(result.plan().contains("运营诊断：提升数码品类销量"));
        assertTrue(result.plan().contains("审批：无需审批"));
    }

    @Test
    void shouldReturnPendingManualForOperationDiagnosisWithoutProductOpsSuggestion() {
        ReviewResult result = reviewer.review(
                AgentContext.operationDiagnosis("提升销量", "全店"),
                List.of(result("ISSUE_COUPON"), result("CANCEL_ORDER")),
                false);

        assertEquals("PENDING_MANUAL", result.status());
        assertFalse(result.approvalRequired());
    }

    private AgentContext context(String anomalyType) {
        return new AgentContext("EC-REVIEW-001", anomalyType);
    }

    private AgentResult result(String action) {
        return new AgentResult(action, Map.of("orderNo", "EC-REVIEW-001"),
                action + " reason", 0.8, "raw-" + action);
    }
}
