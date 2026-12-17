package com.ecops.service;

import com.ecops.dto.OrderCreateRequest;
import com.ecops.dto.OrderItemRequest;
import com.ecops.entity.Order;
import com.ecops.entity.OrderItem;
import com.ecops.entity.Sku;
import com.ecops.entity.Spu;
import com.ecops.entity.Stock;
import com.ecops.entity.UserMessage;
import com.ecops.mapper.OrderItemMapper;
import com.ecops.mapper.OrderMapper;
import com.ecops.mapper.SkuMapper;
import com.ecops.mapper.SpuMapper;
import com.ecops.mapper.StockFlowMapper;
import com.ecops.mapper.StockMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 多商品下单单元测试：重复 SKU 合并、按 skuId 排序、库存不足中止、购物车条目非法整单失败、单商品兼容。
 */
@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private StockMapper stockMapper;
    @Mock
    private StockFlowMapper stockFlowMapper;
    @Mock
    private SkuMapper skuMapper;
    @Mock
    private SpuMapper spuMapper;
    @Mock
    private OrderMapper orderMapper;
    @Mock
    private OrderItemMapper orderItemMapper;
    @Mock
    private CartService cartService;
    @Mock
    private UserMessageService userMessageService;

    @InjectMocks
    private OrderService orderService;

    @Test
    void shouldMergeDuplicateSkusAndSortBySkuIdAscending() {
        givenOnShelfSku(1001L, "10.00");
        givenOnShelfSku(1002L, "20.00");
        when(stockMapper.selectOne(any())).thenReturn(
                stock(1001L, 10), stock(1002L, 10));
        when(stockMapper.lockStock(6001L, 2, 0)).thenReturn(1);
        when(stockMapper.lockStock(6002L, 4, 0)).thenReturn(1);
        stubOrderInsert();

        OrderCreateRequest request = request(
                item(1002L, 1), item(1001L, 2), item(1002L, 3));
        request.setCartItemIds(List.of(11L, 12L));

        Long orderId = orderService.createOrder(1L, request);

        assertEquals(900L, orderId);
        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).insert(orderCaptor.capture());
        assertEquals(0, new BigDecimal("100.00").compareTo(orderCaptor.getValue().getTotalAmount()));

        ArgumentCaptor<OrderItem> itemCaptor = ArgumentCaptor.forClass(OrderItem.class);
        verify(orderItemMapper, times(2)).insert(itemCaptor.capture());
        List<OrderItem> savedItems = itemCaptor.getAllValues();
        assertEquals(1001L, savedItems.get(0).getSkuId());
        assertEquals(2, savedItems.get(0).getQuantity());
        assertEquals(0, new BigDecimal("20.00").compareTo(savedItems.get(0).getTotalPrice()));
        assertEquals(1002L, savedItems.get(1).getSkuId());
        assertEquals(4, savedItems.get(1).getQuantity());
        assertEquals(0, new BigDecimal("80.00").compareTo(savedItems.get(1).getTotalPrice()));

        InOrder lockOrder = inOrder(stockMapper);
        lockOrder.verify(stockMapper).lockStock(6001L, 2, 0);
        lockOrder.verify(stockMapper).lockStock(6002L, 4, 0);
        verify(cartService).removeSelectedItems(1L, List.of(11L, 12L));
        verify(userMessageService).sendMessage(eq(1L), eq(UserMessage.TYPE_ORDER),
                eq("订单已创建，待支付"), anyString(), eq("ORDER"), anyString(), eq("/portal/orders"));
    }

    @Test
    void shouldProcessAndLockStockInSkuIdAscendingOrder() {
        givenOnShelfSku(1001L, "10.00");
        givenOnShelfSku(1002L, "20.00");
        givenOnShelfSku(1003L, "30.00");
        when(stockMapper.selectOne(any())).thenReturn(
                stock(1001L, 10), stock(1002L, 10), stock(1003L, 10));
        when(stockMapper.lockStock(6001L, 2, 0)).thenReturn(1);
        when(stockMapper.lockStock(6002L, 3, 0)).thenReturn(1);
        when(stockMapper.lockStock(6003L, 1, 0)).thenReturn(1);
        stubOrderInsert();

        orderService.createOrder(1L, request(
                item(1003L, 1), item(1001L, 2), item(1002L, 3)));

        InOrder lockOrder = inOrder(stockMapper);
        lockOrder.verify(stockMapper).lockStock(6001L, 2, 0);
        lockOrder.verify(stockMapper).lockStock(6002L, 3, 0);
        lockOrder.verify(stockMapper).lockStock(6003L, 1, 0);

        ArgumentCaptor<OrderItem> itemCaptor = ArgumentCaptor.forClass(OrderItem.class);
        verify(orderItemMapper, times(3)).insert(itemCaptor.capture());
        List<OrderItem> savedItems = itemCaptor.getAllValues();
        assertEquals(List.of(1001L, 1002L, 1003L),
                savedItems.stream().map(OrderItem::getSkuId).toList());
        assertEquals(List.of(2, 3, 1),
                savedItems.stream().map(OrderItem::getQuantity).toList());
    }

    @Test
    void shouldAbortRemainingStepsWhenStockInsufficient() {
        givenOnShelfSku(1001L, "10.00");
        givenOnShelfSku(1002L, "20.00");
        when(stockMapper.selectOne(any())).thenReturn(
                stock(1001L, 5), stock(1002L, 1));
        when(stockMapper.lockStock(6001L, 1, 0)).thenReturn(1);
        stubOrderInsert();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> orderService.createOrder(1L, request(item(1001L, 1), item(1002L, 2))));

        assertTrue(error.getMessage().contains("库存不足：skuId=1002"));
        verify(stockMapper).lockStock(6001L, 1, 0);
        verify(stockMapper, never()).lockStock(eq(6002L), any(), any());
        verify(cartService, never()).removeSelectedItems(any(), any());
        verify(userMessageService, never()).sendMessage(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldFailWholeOrderWhenCartItemIdsInvalid() {
        givenOnShelfSku(1001L, "10.00");
        when(stockMapper.selectOne(any())).thenReturn(stock(1001L, 5));
        when(stockMapper.lockStock(6001L, 1, 0)).thenReturn(1);
        stubOrderInsert();
        doThrow(new IllegalArgumentException("购物车条目不存在或已失效"))
                .when(cartService).removeSelectedItems(1L, List.of(99L));

        OrderCreateRequest request = request(item(1001L, 1));
        request.setCartItemIds(List.of(99L));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> orderService.createOrder(1L, request));

        assertEquals("购物车条目不存在或已失效", error.getMessage());
        verify(cartService).removeSelectedItems(1L, List.of(99L));
        verify(userMessageService, never()).sendMessage(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldKeepSingleSkuBuyNowCompatible() {
        givenOnShelfSku(1001L, "10.00");
        when(stockMapper.selectOne(any())).thenReturn(stock(1001L, 5));
        when(stockMapper.lockStock(6001L, 2, 0)).thenReturn(1);
        stubOrderInsert();

        OrderCreateRequest request = new OrderCreateRequest();
        request.setSkuId(1001L);
        request.setQuantity(2);
        fillReceiver(request);

        Long orderId = orderService.createOrder(1L, request);

        assertEquals(900L, orderId);
        ArgumentCaptor<OrderItem> itemCaptor = ArgumentCaptor.forClass(OrderItem.class);
        verify(orderItemMapper).insert(itemCaptor.capture());
        assertEquals(1001L, itemCaptor.getValue().getSkuId());
        assertEquals(2, itemCaptor.getValue().getQuantity());
        verify(stockMapper).lockStock(6001L, 2, 0);
        verify(cartService).removeSelectedItems(1L, null);
        verify(userMessageService).sendMessage(eq(1L), eq(UserMessage.TYPE_ORDER),
                eq("订单已创建，待支付"), anyString(), eq("ORDER"), anyString(), eq("/portal/orders"));
    }

    private void givenOnShelfSku(Long skuId, String price) {
        Sku sku = new Sku();
        sku.setId(skuId);
        sku.setSpuId(skuId + 1000L);
        sku.setPrice(new BigDecimal(price));
        sku.setStatus(Sku.STATUS_ON);
        sku.setIsDeleted(0);
        when(skuMapper.selectById(skuId)).thenReturn(sku);

        Spu spu = new Spu();
        spu.setId(skuId + 1000L);
        spu.setStatus(Spu.STATUS_ON);
        spu.setIsDeleted(0);
        when(spuMapper.selectById(skuId + 1000L)).thenReturn(spu);
    }

    private Stock stock(Long skuId, int availableQty) {
        Stock stock = new Stock();
        stock.setId(skuId + 5000L);
        stock.setSkuId(skuId);
        stock.setAvailableQty(availableQty);
        stock.setLockedQty(0);
        stock.setVersion(0);
        stock.setIsDeleted(0);
        return stock;
    }

    private void stubOrderInsert() {
        when(orderMapper.insert(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            order.setId(900L);
            return 1;
        });
    }

    private OrderItemRequest item(Long skuId, int quantity) {
        OrderItemRequest item = new OrderItemRequest();
        item.setSkuId(skuId);
        item.setQuantity(quantity);
        return item;
    }

    private OrderCreateRequest request(OrderItemRequest... items) {
        OrderCreateRequest request = new OrderCreateRequest();
        request.setItems(List.of(items));
        fillReceiver(request);
        return request;
    }

    private void fillReceiver(OrderCreateRequest request) {
        request.setReceiverName("测试用户");
        request.setReceiverPhone("13800138000");
        request.setReceiverAddress("上海市测试路 1 号");
    }
}
