package com.ecops.service.agent;

import com.ecops.entity.Category;
import com.ecops.entity.CouponTemplate;
import com.ecops.entity.OrderItem;
import com.ecops.entity.Sku;
import com.ecops.entity.Spu;
import com.ecops.entity.Stock;
import com.ecops.infrastructure.llm.AgentJsonParser;
import com.ecops.infrastructure.llm.DeepSeekClient;
import com.ecops.mapper.CategoryMapper;
import com.ecops.mapper.CouponTemplateMapper;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.SpuMapper;
import com.ecops.mapper.StockMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * ProductOpsAgent 单元测试：只读查询、只输出建议/草稿、动作白名单约束。
 */
class ProductOpsAgentTest {

    private static final double EXPECTED_CONFIDENCE = 0.8;

    private CategoryMapper categoryMapper;
    private SpuMapper spuMapper;
    private SkuMapper skuMapper;
    private StockMapper stockMapper;
    private OrderItemMapper orderItemMapper;
    private CouponTemplateMapper couponTemplateMapper;
    private DeepSeekClient deepSeekClient;
    private ToolCallLogger toolCallLogger;
    private ProductOpsAgent agent;

    @BeforeEach
    void setUp() {
        categoryMapper = mock(CategoryMapper.class);
        spuMapper = mock(SpuMapper.class);
        skuMapper = mock(SkuMapper.class);
        stockMapper = mock(StockMapper.class);
        orderItemMapper = mock(OrderItemMapper.class);
        couponTemplateMapper = mock(CouponTemplateMapper.class);
        deepSeekClient = mock(DeepSeekClient.class);
        toolCallLogger = mock(ToolCallLogger.class);
        AgentJsonParser parser = new AgentJsonParser(new ObjectMapper());
        agent = new ProductOpsAgent(categoryMapper, spuMapper, skuMapper, stockMapper,
                orderItemMapper, couponTemplateMapper, deepSeekClient, parser,
                new ObjectMapper(), toolCallLogger);
    }

    @Test
    void shouldOnlyAllowProductOpsActions() {
        assertEquals(List.of(
                "SUGGEST_LISTING", "SUGGEST_PRICE", "REPLENISH_STOCK",
                "SUGGEST_COUPON", "SUGGEST_CATEGORY", "GENERATE_COPY"),
                ProductOpsAgent.ALLOWED_ACTIONS);
    }

    @Test
    void shouldReturnSuggestionAndReadOnlyQueryProductData() {
        stubData();
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "```json\n{\"action\":\"SUGGEST_PRICE\",\"params\":{\"skuId\":1001,\"suggestedPrice\":89.00},\"reason\":\"竞品价格更低，建议小幅调价\"}\n```");

        AgentContext context = AgentContext.operationDiagnosis("提升数码影音销量", "数码影音")
                .withStep(1L, 10L);
        AgentResult result = agent.execute(context);

        assertEquals("SUGGEST_PRICE", result.action());
        assertEquals(89.0, ((Number) result.params().get("suggestedPrice")).doubleValue(), 0.0001);
        assertEquals(EXPECTED_CONFIDENCE, result.confidence(), 0.0001);
        assertFalse(result.degraded());

        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(deepSeekClient).chat(contains("ProductOpsAgent"), userPromptCaptor.capture());
        String prompt = userPromptCaptor.getValue();
        assertTrue(prompt.contains("提升数码影音销量"));
        assertTrue(prompt.contains("数码影音"));
        assertTrue(prompt.contains("满100减10"));
        assertTrue(prompt.contains("SUGGEST_PRICE"));
        assertTrue(prompt.contains("GENERATE_COPY"));

        verify(toolCallLogger).record(eq(10L), eq("查分类"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查SPU"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查SKU"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查库存"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查销量"), any(), any());
        verify(toolCallLogger).record(eq(10L), eq("查优惠券模板"), any(), any());

        // 只读：除 selectList 外不得调用任何 Mapper 写方法
        verify(categoryMapper).selectList(any());
        verify(spuMapper).selectList(any());
        verify(skuMapper).selectList(any());
        verify(stockMapper).selectList(any());
        verify(orderItemMapper).selectList(any());
        verify(couponTemplateMapper).selectList(any());
        verifyNoMoreInteractions(categoryMapper, spuMapper, skuMapper,
                stockMapper, orderItemMapper, couponTemplateMapper);
    }

    @Test
    void shouldReturnFallbackWhenLlmReturnsNonProductOpsAction() {
        stubData();
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn(
                "{\"action\":\"REFUND_MONEY\",\"params\":{\"amount\":99},\"reason\":\"试图退款写库\"}");

        AgentResult result = agent.execute(AgentContext.operationDiagnosis("提升销量", "全店"));

        assertEquals("MANUAL_CHECK", result.action());
        assertTrue(result.degraded());
        assertTrue(result.reason().contains("不属于本 Agent 的动作"));
    }

    @Test
    void shouldReturnFallbackWhenLlmOutputIsMalformed() {
        stubData();
        when(deepSeekClient.chat(anyString(), anyString())).thenReturn("bad-json");

        AgentResult result = agent.execute(AgentContext.operationDiagnosis("提升销量", "全店"));

        assertEquals("MANUAL_CHECK", result.action());
        assertEquals("LLM解析失败", result.reason());
        assertEquals(0.0, result.confidence(), 0.0001);
        assertTrue(result.degraded());
        assertEquals("bad-json", result.rawOutput());
    }

    private void stubData() {
        when(categoryMapper.selectList(any())).thenReturn(List.of(category(1L, "数码影音")));
        when(spuMapper.selectList(any())).thenReturn(List.of(spu(1L, 1L, "无线蓝牙耳机")));
        when(skuMapper.selectList(any())).thenReturn(List.of(
                sku(1001L, 1L, "SKU1001", "无线蓝牙耳机 标准版", "标准版", new BigDecimal("99.00"))));
        when(stockMapper.selectList(any())).thenReturn(List.of(stock(1001L, 3, 0)));
        when(orderItemMapper.selectList(any())).thenReturn(List.of(orderItem(1001L, 5)));
        when(couponTemplateMapper.selectList(any())).thenReturn(List.of(
                couponTemplate(1L, "满100减10", new BigDecimal("10.00"), new BigDecimal("100.00"))));
    }

    private Category category(Long id, String name) {
        Category category = new Category();
        category.setId(id);
        category.setParentId(0L);
        category.setName(name);
        category.setSort(1);
        category.setStatus(1);
        return category;
    }

    private Spu spu(Long id, Long categoryId, String name) {
        Spu spu = new Spu();
        spu.setId(id);
        spu.setCategoryId(categoryId);
        spu.setSpuName(name);
        spu.setSubtitle(name + " 品质优选");
        spu.setStatus(1);
        return spu;
    }

    private Sku sku(Long id, Long spuId, String code, String name, String spec, BigDecimal price) {
        Sku sku = new Sku();
        sku.setId(id);
        sku.setSpuId(spuId);
        sku.setSkuCode(code);
        sku.setSkuName(name);
        sku.setSpecName(spec);
        sku.setPrice(price);
        sku.setStatus(1);
        return sku;
    }

    private Stock stock(Long skuId, int availableQty, int lockedQty) {
        Stock stock = new Stock();
        stock.setSkuId(skuId);
        stock.setAvailableQty(availableQty);
        stock.setLockedQty(lockedQty);
        stock.setVersion(0);
        return stock;
    }

    private OrderItem orderItem(Long skuId, int quantity) {
        OrderItem item = new OrderItem();
        item.setSkuId(skuId);
        item.setQuantity(quantity);
        item.setPrice(new BigDecimal("99.00"));
        item.setTotalPrice(new BigDecimal("99.00"));
        return item;
    }

    private CouponTemplate couponTemplate(Long id, String name, BigDecimal amount, BigDecimal threshold) {
        CouponTemplate template = new CouponTemplate();
        template.setId(id);
        template.setName(name);
        template.setAmount(amount);
        template.setThreshold(threshold);
        template.setTotalQty(100);
        template.setIssuedQty(0);
        template.setStatus(CouponTemplate.STATUS_ENABLED);
        return template;
    }
}
