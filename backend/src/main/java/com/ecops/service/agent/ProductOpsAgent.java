package com.ecops.service.agent;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 商品运营执行 Agent（ProductOpsAgent）。
 * <p>工具：查分类、查 SPU、查 SKU、查库存、查销量、查优惠券模板（全部只读）。</p>
 * <p>允许动作：SUGGEST_LISTING、SUGGEST_PRICE、REPLENISH_STOCK、
 * SUGGEST_COUPON、SUGGEST_CATEGORY、GENERATE_COPY。</p>
 * <p>红线：只输出建议/文案草稿，不执行任何写库操作（不改价、上下架、发券、改库存、改订单）。</p>
 */
@Service
public class ProductOpsAgent implements BaseAgent {

    private static final Logger log = LoggerFactory.getLogger(ProductOpsAgent.class);

    public static final List<String> ALLOWED_ACTIONS = List.of(
            "SUGGEST_LISTING", "SUGGEST_PRICE", "REPLENISH_STOCK",
            "SUGGEST_COUPON", "SUGGEST_CATEGORY", "GENERATE_COPY");

    /** 写入 Prompt / 工具日志的样本上限，避免数据量过大 */
    private static final int SAMPLE_LIMIT = 30;

    private final CategoryMapper categoryMapper;
    private final SpuMapper spuMapper;
    private final SkuMapper skuMapper;
    private final StockMapper stockMapper;
    private final OrderItemMapper orderItemMapper;
    private final CouponTemplateMapper couponTemplateMapper;
    private final DeepSeekClient deepSeekClient;
    private final AgentJsonParser jsonParser;
    private final ObjectMapper objectMapper;
    private final ToolCallLogger toolCallLogger;

    public ProductOpsAgent(CategoryMapper categoryMapper,
                           SpuMapper spuMapper,
                           SkuMapper skuMapper,
                           StockMapper stockMapper,
                           OrderItemMapper orderItemMapper,
                           CouponTemplateMapper couponTemplateMapper,
                           DeepSeekClient deepSeekClient,
                           AgentJsonParser jsonParser,
                           ObjectMapper objectMapper,
                           ToolCallLogger toolCallLogger) {
        this.categoryMapper = categoryMapper;
        this.spuMapper = spuMapper;
        this.skuMapper = skuMapper;
        this.stockMapper = stockMapper;
        this.orderItemMapper = orderItemMapper;
        this.couponTemplateMapper = couponTemplateMapper;
        this.deepSeekClient = deepSeekClient;
        this.jsonParser = jsonParser;
        this.objectMapper = objectMapper;
        this.toolCallLogger = toolCallLogger;
    }

    @Override
    public AgentResult execute(AgentContext context) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("taskType", context.taskType());
        data.put("goal", context.goal());
        data.put("scope", context.scope());
        data.put("categories", queryCategories(context));
        data.put("spus", querySpus(context));
        data.put("skus", querySkus(context));
        data.put("lowStockTop10", queryLowStock(context));
        data.put("salesTop10", querySalesTop10(context));
        data.put("couponTemplates", queryCouponTemplates(context));

        String systemPrompt = AgentSupport.systemPrompt(
                "你是 ECops 的商品运营执行 Agent（ProductOpsAgent），负责基于商品、分类、库存、销量与优惠券模板数据，"
                        + "输出补货、上下架、调价、优惠券投放、分类与文案建议或草稿。"
                        + "你只能输出建议/草稿，不得直接改价、上下架、发券、改库存或改订单。",
                ALLOWED_ACTIONS);
        String userPrompt = AgentSupport.diagnosisUserPrompt(
                context.goal(),
                context.scope(),
                AgentSupport.chooseActionInstruction(
                        "商品、分类、库存、销量与优惠券模板数据，面向运营目标给出建议或文案草稿", ALLOWED_ACTIONS),
                data,
                objectMapper);

        String rawOutput = deepSeekClient.chat(systemPrompt, userPrompt);
        AgentResult result = AgentSupport.toResult(jsonParser.parse(rawOutput), rawOutput, ALLOWED_ACTIONS);
        log.debug("ProductOpsAgent 执行完成, goal={}, scope={}, action={}, degraded={}",
                context.goal(), context.scope(), result.action(), result.degraded());
        return result;
    }

    private List<Map<String, Object>> queryCategories(AgentContext context) {
        List<Category> raw = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getIsDeleted, 0)
                .orderByAsc(Category::getSort));
        List<Category> list = raw == null ? List.of() : raw;
        List<Map<String, Object>> data = list.stream().limit(SAMPLE_LIMIT).map(category -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("categoryId", category.getId());
            item.put("name", category.getName());
            item.put("status", category.getStatus());
            return item;
        }).toList();
        toolCallLogger.record(context.stepId(), "查分类", Map.of(), data);
        return data;
    }

    private List<Map<String, Object>> querySpus(AgentContext context) {
        List<Spu> raw = spuMapper.selectList(new LambdaQueryWrapper<Spu>()
                .eq(Spu::getIsDeleted, 0)
                .orderByAsc(Spu::getId));
        List<Spu> list = raw == null ? List.of() : raw;
        List<Map<String, Object>> data = list.stream().limit(SAMPLE_LIMIT).map(spu -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("spuId", spu.getId());
            item.put("categoryId", spu.getCategoryId());
            item.put("spuName", spu.getSpuName());
            item.put("subtitle", spu.getSubtitle());
            item.put("status", spu.getStatus());
            return item;
        }).toList();
        toolCallLogger.record(context.stepId(), "查SPU", Map.of(), data);
        return data;
    }

    private List<Map<String, Object>> querySkus(AgentContext context) {
        List<Sku> raw = skuMapper.selectList(new LambdaQueryWrapper<Sku>()
                .eq(Sku::getIsDeleted, 0)
                .orderByAsc(Sku::getId));
        List<Sku> list = raw == null ? List.of() : raw;
        List<Map<String, Object>> data = list.stream().limit(SAMPLE_LIMIT).map(sku -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("skuId", sku.getId());
            item.put("spuId", sku.getSpuId());
            item.put("skuCode", sku.getSkuCode());
            item.put("skuName", sku.getSkuName());
            item.put("specName", sku.getSpecName());
            item.put("price", sku.getPrice());
            item.put("status", sku.getStatus());
            return item;
        }).toList();
        toolCallLogger.record(context.stepId(), "查SKU", Map.of(), data);
        return data;
    }

    private List<Map<String, Object>> queryLowStock(AgentContext context) {
        List<Stock> raw = stockMapper.selectList(new LambdaQueryWrapper<Stock>()
                .eq(Stock::getIsDeleted, 0));
        List<Stock> list = raw == null ? List.of() : raw;
        List<Map<String, Object>> data = list.stream()
                .sorted(Comparator.comparingInt(stock ->
                        stock.getAvailableQty() == null ? Integer.MAX_VALUE : stock.getAvailableQty()))
                .limit(10)
                .map(stock -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("skuId", stock.getSkuId());
                    item.put("availableQty", stock.getAvailableQty());
                    item.put("lockedQty", stock.getLockedQty());
                    return item;
                }).toList();
        toolCallLogger.record(context.stepId(), "查库存", Map.of(), data);
        return data;
    }

    private List<Map<String, Object>> querySalesTop10(AgentContext context) {
        List<OrderItem> raw = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getIsDeleted, 0));
        List<OrderItem> list = raw == null ? List.of() : raw;
        Map<Long, Long> quantityBySku = new HashMap<>();
        for (OrderItem item : list) {
            if (item.getSkuId() == null) {
                continue;
            }
            long quantity = item.getQuantity() == null ? 0L : item.getQuantity();
            quantityBySku.merge(item.getSkuId(), quantity, Long::sum);
        }
        List<Map<String, Object>> data = quantityBySku.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue().reversed())
                .limit(10)
                .map(entry -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("skuId", entry.getKey());
                    item.put("salesQty", entry.getValue());
                    return item;
                }).toList();
        toolCallLogger.record(context.stepId(), "查销量", Map.of(), data);
        return data;
    }

    private List<Map<String, Object>> queryCouponTemplates(AgentContext context) {
        List<CouponTemplate> raw = couponTemplateMapper.selectList(new LambdaQueryWrapper<CouponTemplate>()
                .eq(CouponTemplate::getIsDeleted, 0));
        List<CouponTemplate> list = raw == null ? List.of() : raw;
        List<Map<String, Object>> data = list.stream().limit(SAMPLE_LIMIT).map(template -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("templateId", template.getId());
            item.put("name", template.getName());
            item.put("amount", template.getAmount());
            item.put("threshold", template.getThreshold());
            item.put("totalQty", template.getTotalQty());
            item.put("issuedQty", template.getIssuedQty());
            item.put("status", template.getStatus());
            return item;
        }).toList();
        toolCallLogger.record(context.stepId(), "查优惠券模板", Map.of(), data);
        return data;
    }
}
