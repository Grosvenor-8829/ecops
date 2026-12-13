<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createOrder } from '../../api/order'

/**
 * 本切片没有商品查询接口，商品信息使用固定演示数据；
 * 提交时只传 skuId/quantity/addressId，真实单价由后端 sku 表决定。
 */
const product = {
  skuId: 1001,
  name: '演示商品',
  price: 99.0,
}

/** 收货地址 ID：本切片契约必填，页面暂不提供地址选择 */
const DEMO_ADDRESS_ID = 1

const quantity = ref(1)
const submitting = ref(false)
/** 提交成功后锁定按钮，防止演示时重复下单（后端幂等控制不在本切片范围） */
const submitted = ref(false)

const totalAmount = computed(() => (product.price * quantity.value).toFixed(2))

async function submitOrder() {
  if (submitting.value || submitted.value) {
    return
  }
  submitting.value = true
  try {
    const orderId = await createOrder({
      skuId: product.skuId,
      quantity: quantity.value,
      addressId: DEMO_ADDRESS_ID,
    })
    submitted.value = true
    ElMessage.success(`下单成功，订单ID：${orderId}`)
  } catch (error) {
    const message = error instanceof Error ? error.message : '下单失败，请稍后重试'
    ElMessage.error(message)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="order-confirm">
    <el-card class="product-card" shadow="never">
      <div class="product-image" aria-hidden="true">商品图</div>
      <div class="product-info">
        <h3 class="product-name">{{ product.name }}</h3>
        <p class="product-sku">SKU：{{ product.skuId }}（演示数据）</p>
        <p class="product-price">¥{{ product.price.toFixed(2) }}</p>
        <div class="quantity-row">
          <span class="quantity-label">购买数量</span>
          <el-input-number v-model="quantity" :min="1" :max="99" size="large" />
        </div>
      </div>
    </el-card>

    <div class="settlement-bar">
      <div class="settlement-summary">
        合计
        <span class="settlement-amount">¥{{ totalAmount }}</span>
      </div>
      <el-button
        class="settlement-submit"
        type="primary"
        size="large"
        :loading="submitting"
        :disabled="submitted"
        @click="submitOrder"
      >
        {{ submitted ? '已提交' : '提交订单' }}
      </el-button>
    </div>
  </div>
</template>

<style scoped>
.order-confirm {
  /* 与 Portal 电商橙主色保持一致 */
  --el-color-primary: #ff5000;
  --el-color-primary-light-3: #ff7a33;
  --el-color-primary-light-5: #ffa366;
  --el-color-primary-light-7: #ffc199;
  --el-color-primary-light-8: #ffd1b3;
  --el-color-primary-light-9: #fff0e6;
  --el-color-primary-dark-2: #cc4000;

  /* 为底部固定结算栏留出空间 */
  padding-bottom: 88px;
}

.product-card {
  margin-bottom: 16px;
}

.product-card :deep(.el-card__body) {
  display: flex;
  gap: 20px;
}

.product-image {
  flex: 0 0 160px;
  width: 160px;
  height: 160px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 6px;
  background: #f5f7fa;
  font-size: 14px;
  color: #c0c4cc;
}

.product-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.product-name {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.product-sku {
  margin: 0;
  font-size: 12px;
  color: #909399;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.product-price {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #ff5000;
}

.quantity-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: auto;
}

.quantity-label {
  font-size: 14px;
  color: #606266;
}

/* 结算栏在 PC 与 H5 均固定于视口底部；PC 下宽度与 1200px 内容容器对齐 */
.settlement-bar {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 101;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 24px;
  max-width: 1200px;
  margin: 0 auto;
  padding: 12px 16px;
  box-sizing: border-box;
  border: 1px solid #ebeef5;
  border-bottom: none;
  border-radius: 8px 8px 0 0;
  background: #fff;
  box-shadow: 0 -2px 8px rgba(0, 0, 0, 0.06);
}

.settlement-summary {
  font-size: 14px;
  color: #606266;
}

.settlement-amount {
  margin-left: 8px;
  font-size: 22px;
  font-weight: 700;
  color: #ff5000;
}

/* 触控目标不小于 44px */
.settlement-submit {
  min-width: 96px;
  min-height: 44px;
}

/* H5：商品卡片垂直排列，底部结算栏 fixed 覆盖底部 Tab 栏 */
@media (max-width: 767px) {
  .product-card :deep(.el-card__body) {
    flex-direction: column;
    padding: 12px;
  }

  .product-image {
    width: 100%;
    height: 200px;
    flex: none;
  }

  .product-info {
    gap: 6px;
  }

  .quantity-row {
    margin-top: 8px;
  }

  .quantity-row :deep(.el-input-number) {
    width: 200px;
  }

  /* 数量加减按钮触控目标 44x44 */
  .quantity-row :deep(.el-input-number__decrease),
  .quantity-row :deep(.el-input-number__increase) {
    top: 0;
    bottom: 0;
    width: 44px;
    height: auto;
  }

  .quantity-row :deep(.el-input-number .el-input__wrapper) {
    min-height: 44px;
    padding-left: 44px;
    padding-right: 44px;
  }

  .settlement-bar {
    max-width: none;
    padding: 8px 12px calc(8px + env(safe-area-inset-bottom));
    border: none;
    border-top: 1px solid #ebeef5;
    border-radius: 0;
  }

  .settlement-amount {
    font-size: 20px;
  }
}
</style>
