<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createPortalOrder,
  getPortalProductDetail,
  listMyAddresses,
  listMyCart,
} from '../../api/portal'
import type {
  CartItemVO,
  PortalOrderCreateRequest,
  PortalProductDetailVO,
  PortalSkuVO,
  UserAddressVO,
} from '../../api/portal'

const route = useRoute()
const router = useRouter()

const fromCart = computed(() => route.query.from === 'cart')

const detail = ref<PortalProductDetailVO | null>(null)
const sku = ref<PortalSkuVO | null>(null)
const cartItems = ref<CartItemVO[]>([])
const loading = ref(false)
const submitting = ref(false)
const quantity = ref(1)
const addresses = ref<UserAddressVO[]>([])
const selectedAddressId = ref<number | null>(null)

const form = reactive({
  receiverName: '',
  receiverPhone: '',
  receiverAddress: '',
})

const hasOrderItems = computed(() =>
  fromCart.value ? cartItems.value.length > 0 : Boolean(detail.value && sku.value),
)

const cartHasInvalid = computed(
  () => fromCart.value && cartItems.value.some((item) => !item.valid),
)

const totalAmount = computed(() => {
  if (fromCart.value) {
    return cartItems.value
      .reduce(
        (sum, item) => sum + Number(item.subtotal ?? Number(item.price ?? 0) * item.quantity),
        0,
      )
      .toFixed(2)
  }
  if (!sku.value) {
    return '0.00'
  }
  return (Number(sku.value.price) * quantity.value).toFixed(2)
})

function parseCartIds(value: unknown): number[] {
  if (typeof value !== 'string') {
    return []
  }
  const ids: number[] = []
  for (const part of value.split(',')) {
    const parsed = Number(part.trim())
    if (Number.isInteger(parsed) && parsed > 0 && !ids.includes(parsed)) {
      ids.push(parsed)
    }
  }
  return ids
}

async function loadProduct() {
  const spuId = Number(route.query.spuId)
  const skuId = Number(route.query.skuId)
  const queryQuantity = Number(route.query.quantity)
  if (!Number.isInteger(spuId) || spuId <= 0 || !Number.isInteger(skuId) || skuId <= 0) {
    ElMessage.error('缺少商品规格信息，请重新选择商品')
    return
  }
  if (Number.isInteger(queryQuantity) && queryQuantity > 0) {
    quantity.value = Math.min(queryQuantity, 99)
  }
  try {
    detail.value = await getPortalProductDetail(spuId)
    sku.value = detail.value.skus.find((item) => item.id === skuId) ?? null
    if (!sku.value) {
      ElMessage.error('所选规格已下架，请重新选择')
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载商品信息失败')
  }
}

async function loadCartItems() {
  const ids = parseCartIds(route.query.cartItemIds)
  if (!ids.length) {
    ElMessage.error('缺少购物车商品信息，请重新选择')
    return
  }
  try {
    const all = await listMyCart()
    const idSet = new Set(ids)
    const selected = all.filter((item) => idSet.has(item.id))
    if (selected.length !== ids.length) {
      ElMessage.error('部分购物车商品已失效，请返回购物车重新选择')
    }
    cartItems.value = selected
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载购物车商品失败')
  }
}

async function loadAddresses() {
  try {
    addresses.value = await listMyAddresses()
    const preferred =
      addresses.value.find((item) => item.isDefault === 1) ?? addresses.value[0] ?? null
    if (preferred) {
      applyAddress(preferred)
    }
  } catch {
    // 地址簿加载失败不阻塞手动填写收货信息
  }
}

function applyAddress(address: UserAddressVO) {
  selectedAddressId.value = address.id
  form.receiverName = address.receiverName
  form.receiverPhone = address.receiverPhone
  form.receiverAddress = address.receiverAddress
}

function handleReceiverInput() {
  selectedAddressId.value = null
}

async function handleAbandon() {
  try {
    await ElMessageBox.confirm(
      '确定放弃本次订单吗？已填写的收货信息不会保存，也不会生成订单。',
      '放弃订单',
      {
        type: 'warning',
        confirmButtonText: '放弃订单',
        cancelButtonText: '继续结算',
      },
    )
  } catch {
    return
  }
  if (fromCart.value) {
    router.push('/portal/cart')
    return
  }
  const spuId = detail.value?.id ?? Number(route.query.spuId)
  if (Number.isInteger(spuId) && spuId > 0) {
    router.push(`/portal/products/${spuId}`)
  } else {
    router.push('/portal')
  }
}

async function submitOrder() {
  if (!hasOrderItems.value) {
    return
  }
  if (fromCart.value && cartHasInvalid.value) {
    ElMessage.error('存在已下架或失效商品，请返回购物车调整')
    return
  }
  const receiverName = form.receiverName.trim()
  const receiverPhone = form.receiverPhone.trim()
  const receiverAddress = form.receiverAddress.trim()
  if (!receiverName) {
    ElMessage.warning('请输入收货人姓名')
    return
  }
  if (!/^1[3-9]\d{9}$/.test(receiverPhone)) {
    ElMessage.warning('请输入正确的 11 位手机号')
    return
  }
  if (!receiverAddress) {
    ElMessage.warning('请输入收货地址')
    return
  }

  const payload: PortalOrderCreateRequest = {
    receiverName,
    receiverPhone,
    receiverAddress,
  }
  if (fromCart.value) {
    payload.items = cartItems.value.map((item) => ({
      skuId: item.skuId,
      quantity: item.quantity,
    }))
    payload.cartItemIds = cartItems.value.map((item) => item.id)
  } else {
    if (!sku.value) {
      return
    }
    payload.skuId = sku.value.id
    payload.quantity = quantity.value
  }

  submitting.value = true
  try {
    const orderId = await createPortalOrder(payload)
    ElMessage.success(`下单成功，订单ID：${orderId}`)
    window.dispatchEvent(new CustomEvent('ecops:cart-updated'))
    window.dispatchEvent(new CustomEvent('ecops:unread-updated'))
    router.replace('/portal/orders')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '下单失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

function formatPrice(value: number | null | undefined) {
  return value === null || value === undefined ? '-' : `¥${Number(value).toFixed(2)}`
}

function coverText(value: string | null | undefined, fallback: string) {
  const text = (value || '').trim()
  if (!text || /^cover[-_\s]?\d+$/i.test(text)) {
    return fallback
  }
  return text
}

onMounted(async () => {
  loading.value = true
  try {
    if (fromCart.value) {
      await loadCartItems()
    } else {
      await loadProduct()
    }
  } finally {
    loading.value = false
  }
  loadAddresses()
})
</script>

<template>
  <div v-loading="loading" class="order-confirm">
    <template v-if="hasOrderItems">
      <h1 class="confirm-title">确认订单</h1>
      <div class="order-confirm-layout">
      <div class="order-main">
      <el-card v-if="fromCart" class="product-card cart-items-card" shadow="never">
        <div class="cart-confirm-head">
          <span class="section-title">商品清单</span>
          <span class="cart-confirm-count">共 {{ cartItems.length }} 件商品</span>
        </div>
        <div class="confirm-item-list">
          <div
            v-for="item in cartItems"
            :key="item.id"
            class="confirm-item"
            :class="{ 'is-invalid': !item.valid }"
          >
            <div class="confirm-cover">{{ coverText(item.coverPlaceholder, item.categoryName || '商品') }}</div>
            <div class="confirm-info">
              <div class="confirm-name">{{ item.spuName || '商品已失效' }}</div>
              <div class="confirm-sku">
                {{ item.skuName }}
                <span v-if="item.specName"> / {{ item.specName }}</span>
              </div>
              <el-tag v-if="!item.valid" type="info" size="small">
                {{ item.invalidReason || '商品已失效' }}
              </el-tag>
            </div>
            <div class="confirm-price-col">
              <span class="confirm-unit-price">
                {{ formatPrice(item.price) }} × {{ item.quantity }}
              </span>
              <span class="confirm-subtotal">{{ formatPrice(item.subtotal) }}</span>
            </div>
          </div>
        </div>
      </el-card>

      <el-card v-else-if="detail && sku" class="product-card" shadow="never">
        <div class="product-image">{{ coverText(detail.coverPlaceholder, detail.categoryName || '商品') }}</div>
        <div class="product-info">
          <h3 class="product-name">{{ detail.spuName }}</h3>
          <p class="product-sku">{{ sku.skuName }} / {{ sku.specName || '默认规格' }}</p>
          <p class="product-price">{{ formatPrice(sku.price) }}</p>
          <div class="quantity-row">
            <span class="quantity-label">购买数量</span>
            <el-input-number v-model="quantity" :min="1" :max="99" size="large" />
          </div>
        </div>
      </el-card>

      <el-card class="address-card" shadow="never">
        <template #header>
          <span class="section-title">收货信息</span>
        </template>

        <div v-if="addresses.length" class="address-picker">
          <div class="address-picker-head">
            <span class="address-picker-title">选择常用地址</span>
            <el-button link type="primary" @click="router.push('/portal/addresses')">
              管理地址
            </el-button>
          </div>
          <div class="address-option-list">
            <button
              v-for="address in addresses"
              :key="address.id"
              type="button"
              class="address-option"
              :class="{ 'is-active': selectedAddressId === address.id }"
              @click="applyAddress(address)"
            >
              <span class="address-option-top">
                <span class="address-option-name">{{ address.receiverName }}</span>
                <span class="address-option-phone">{{ address.receiverPhone }}</span>
                <el-tag v-if="address.isDefault === 1" type="warning" size="small">默认</el-tag>
              </span>
              <span class="address-option-detail">{{ address.receiverAddress }}</span>
            </button>
          </div>
        </div>
        <div v-else class="address-empty-tip">
          还没有保存的收货地址，可直接在下方填写，或
          <el-button link type="primary" @click="router.push('/portal/addresses')">
            去新增地址
          </el-button>
        </div>

        <el-form label-position="top" class="address-form">
          <el-form-item label="收货人" required>
            <el-input
              v-model="form.receiverName"
              maxlength="50"
              placeholder="请输入收货人姓名"
              @input="handleReceiverInput"
            />
          </el-form-item>
          <el-form-item label="手机号" required>
            <el-input
              v-model="form.receiverPhone"
              maxlength="20"
              placeholder="请输入 11 位手机号"
              @input="handleReceiverInput"
            />
          </el-form-item>
          <el-form-item label="收货地址" required>
            <el-input
              v-model="form.receiverAddress"
              type="textarea"
              :rows="2"
              maxlength="255"
              placeholder="请输入详细收货地址"
              @input="handleReceiverInput"
            />
          </el-form-item>
        </el-form>
      </el-card>
      </div>

      <aside class="order-summary-card" aria-label="订单汇总">
        <h2 class="summary-title">订单汇总</h2>
        <div class="summary-row">
          <span class="summary-label">商品件数</span>
          <span class="summary-value">{{ fromCart ? `${cartItems.length} 件` : `${quantity} 件` }}</span>
        </div>
        <div class="summary-row">
          <span class="summary-label">收货人</span>
          <span class="summary-value">{{ form.receiverName || '待填写' }}</span>
        </div>
        <div class="summary-total">
          <span>合计</span>
          <span class="settlement-amount">¥{{ totalAmount }}</span>
        </div>
        <button
          type="button"
          class="summary-submit"
          :disabled="submitting || (fromCart && cartHasInvalid)"
          @click="submitOrder"
        >
          {{ submitting ? '提交中…' : '提交订单' }}
        </button>
        <button type="button" class="summary-abandon" :disabled="submitting" @click="handleAbandon">
          放弃订单
        </button>
        <p class="summary-tip">演示环境使用 Mock 支付，提交后可在「我的订单」中完成支付。</p>
      </aside>
      </div>

      <div class="settlement-bar">
        <el-button class="settlement-abandon" plain @click="handleAbandon">
          放弃订单
        </el-button>
        <div class="settlement-right">
          <div class="settlement-summary">
            <span v-if="fromCart" class="settlement-count">共 {{ cartItems.length }} 件</span>
            合计
            <span class="settlement-amount">¥{{ totalAmount }}</span>
          </div>
          <el-button
            class="settlement-submit"
            type="primary"
            size="large"
            :loading="submitting"
            :disabled="fromCart && cartHasInvalid"
            @click="submitOrder"
          >
            提交订单
          </el-button>
        </div>
      </div>
    </template>

    <el-empty
      v-else-if="!loading"
      :description="fromCart ? '购物车商品不可用，请重新选择' : '商品信息不可用，请重新选择商品'"
    >
      <el-button type="primary" @click="router.push(fromCart ? '/portal/cart' : '/portal')">
        {{ fromCart ? '返回购物车' : '返回商城' }}
      </el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.order-confirm {
  min-width: 0;
  padding-bottom: 24px;
}

.confirm-title {
  margin: 0 0 14px;
  font-size: var(--text-2xl);
  font-weight: 700;
  color: var(--color-text-1);
}

.order-confirm-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  align-items: start;
  gap: 16px;
}

.order-main {
  min-width: 0;
}

.order-summary-card {
  position: sticky;
  top: 84px;
  min-width: 0;
  padding: 18px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.summary-title {
  margin: 0 0 12px;
  font-size: var(--text-md);
  font-weight: 600;
  color: var(--color-text-1);
}

.summary-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 6px 0;
  font-size: var(--text-sm);
}

.summary-label {
  color: var(--color-text-3);
}

.summary-value {
  min-width: 0;
  color: var(--color-text-2);
  text-align: right;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.summary-total {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-top: 8px;
  padding: 12px 0;
  border-top: 1px solid var(--color-border);
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
}

.summary-total .settlement-amount {
  margin-left: 0;
}

.summary-submit,
.summary-abandon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 44px;
  border-radius: var(--radius-sm);
  font-size: var(--text-base);
  font-weight: 600;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.summary-submit {
  border: 1px solid var(--portal-brand);
  background: var(--portal-brand);
  color: #fff;
}

.summary-submit:hover:not(:disabled) {
  background: var(--portal-brand-hover);
  border-color: var(--portal-brand-hover);
}

.summary-submit:disabled {
  opacity: 0.65;
  cursor: not-allowed;
}

.summary-abandon {
  margin-top: 8px;
  border: 1px solid var(--color-border-strong);
  background: var(--color-bg-surface);
  color: var(--color-text-2);
  font-weight: 500;
}

.summary-abandon:hover:not(:disabled) {
  background: var(--color-bg-hover);
}

.summary-tip {
  margin: 12px 0 0;
  font-size: var(--text-xs);
  line-height: 1.6;
  color: var(--color-text-3);
}

.address-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 16px;
}

.address-form :deep(.el-form-item:nth-child(3)) {
  grid-column: 1 / -1;
}

.order-confirm :deep(.el-card) {
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
  --el-card-padding: 16px;
}

.order-confirm :deep(.el-card__header) {
  padding: 14px 16px;
  border-bottom: 1px solid var(--color-border);
}

.order-confirm :deep(.el-card__body) {
  padding: 16px;
}

.order-confirm :deep(.el-input__wrapper) {
  min-height: 40px;
  border-radius: var(--radius-sm);
}

.order-confirm :deep(.el-textarea__inner) {
  border-radius: var(--radius-sm);
}

.product-card {
  margin-bottom: 16px;
}

.product-card :deep(.el-card__body) {
  display: flex;
  align-items: flex-start;
  gap: 16px;
}

.product-card.cart-items-card :deep(.el-card__body) {
  display: block;
  padding: 16px;
}

.cart-confirm-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.cart-confirm-count {
  font-size: var(--text-sm);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

.confirm-item-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.confirm-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-surface);
}

.confirm-item.is-invalid {
  background: var(--color-bg-subtle);
}

.confirm-cover {
  flex: 0 0 76px;
  width: 76px;
  height: 76px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0 6px;
  box-sizing: border-box;
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: linear-gradient(135deg, var(--color-placeholder-bg) 0%, #f7fbfb 100%);
  color: var(--color-placeholder-fg);
  font-size: var(--text-xs);
  font-weight: 600;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.confirm-info {
  flex: 1;
  min-width: 0;
}

.confirm-name {
  max-width: 100%;
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.confirm-sku {
  max-width: 100%;
  margin-top: 4px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.confirm-price-col {
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
  font-variant-numeric: tabular-nums;
}

.confirm-unit-price {
  font-size: var(--text-xs);
  color: var(--color-text-3);
  white-space: nowrap;
}

.confirm-subtotal {
  font-size: var(--text-md);
  font-weight: 700;
  color: var(--portal-brand-ink);
  white-space: nowrap;
}

.product-image {
  flex: 0 0 140px;
  width: 140px;
  height: 140px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0 8px;
  box-sizing: border-box;
  overflow: hidden;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: linear-gradient(135deg, var(--color-placeholder-bg) 0%, #f7fbfb 100%);
  color: var(--color-placeholder-fg);
  font-size: var(--text-base);
  font-weight: 600;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.product-info {
  flex: 1;
  min-width: 0;
}

.product-name {
  margin: 0;
  font-size: var(--text-xl);
  font-weight: 700;
  color: var(--color-text-1);
  overflow-wrap: anywhere;
}

.product-sku {
  margin: 6px 0 0;
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow-wrap: anywhere;
}

.product-price {
  margin: 8px 0 0;
  font-size: var(--text-2xl);
  font-weight: 700;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
}

.quantity-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 14px;
}

.quantity-label {
  font-size: var(--text-base);
  color: var(--color-text-2);
}

.section-title {
  font-size: var(--text-md);
  font-weight: 600;
  color: var(--color-text-1);
}

.address-card {
  margin-bottom: 16px;
}

.address-picker {
  margin-bottom: 16px;
}

.address-picker-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.address-picker-title {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--color-text-2);
}

.address-option-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.address-option {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 4px;
  width: 100%;
  min-height: 56px;
  padding: 10px 12px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-surface);
  text-align: left;
  cursor: pointer;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.address-option:hover {
  border-color: var(--portal-brand-border);
}

.address-option.is-active {
  border-color: var(--portal-brand);
  background: var(--portal-brand-soft);
}

.address-option-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.address-option-name {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
}

.address-option-phone {
  font-size: var(--text-sm);
  color: var(--color-text-2);
  font-variant-numeric: tabular-nums;
}

.address-option-detail {
  font-size: var(--text-sm);
  line-height: 1.5;
  color: var(--color-text-2);
  overflow-wrap: anywhere;
}

.address-empty-tip {
  margin-bottom: 14px;
  font-size: var(--text-sm);
  line-height: 1.6;
  color: var(--color-text-3);
}

.settlement-bar {
  display: none;
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: var(--z-actionbar);
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  max-width: 1200px;
  margin: 0 auto;
  padding: 12px 16px;
  box-sizing: border-box;
  border: 1px solid var(--color-border);
  border-bottom: none;
  border-radius: var(--radius-md) var(--radius-md) 0 0;
  background: var(--color-bg-surface);
  box-shadow: 0 -2px 10px rgba(16, 24, 40, 0.06);
}

.settlement-abandon {
  min-height: 44px;
}

.settlement-right {
  display: flex;
  align-items: center;
  gap: 20px;
  margin-left: auto;
}

.settlement-summary {
  font-size: var(--text-base);
  color: var(--color-text-2);
  white-space: nowrap;
}

.settlement-count {
  margin-right: 8px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.settlement-amount {
  margin-left: 6px;
  font-size: 22px;
  font-weight: 700;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
}

.settlement-submit {
  min-width: 104px;
  min-height: 44px;
}

@media (max-width: 900px) {
  .order-confirm-layout {
    grid-template-columns: minmax(0, 1fr) 270px;
  }
}

@media (max-width: 767px) {
  .order-confirm {
    padding-bottom: calc(92px + env(safe-area-inset-bottom));
  }

  .confirm-title {
    font-size: var(--text-xl);
  }

  .order-confirm-layout {
    display: block;
  }

  .order-summary-card {
    display: none;
  }

  .address-form {
    grid-template-columns: minmax(0, 1fr);
  }

  .address-form :deep(.el-form-item:nth-child(3)) {
    grid-column: auto;
  }

  .order-confirm :deep(.el-input__wrapper) {
    min-height: 44px;
  }

  .product-card :deep(.el-card__body) {
    flex-direction: column;
    padding: 12px;
  }

  .product-card.cart-items-card :deep(.el-card__body) {
    display: block;
    padding: 12px;
  }

  .product-image {
    width: 100%;
    height: 180px;
    flex: none;
  }

  .quantity-row {
    margin-top: 10px;
  }

  .quantity-row :deep(.el-input-number) {
    width: 140px;
  }

  .confirm-item {
    gap: 10px;
    padding: 8px;
  }

  .confirm-cover {
    flex-basis: 60px;
    width: 60px;
    height: 60px;
  }

  .confirm-unit-price {
    font-size: 11px;
  }

  .address-picker-head :deep(.el-button.is-link) {
    min-height: 44px;
  }

  .address-empty-tip :deep(.el-button.is-link) {
    min-height: 44px;
  }

  .settlement-bar {
    display: flex;
    bottom: 0;
    flex-wrap: wrap;
    gap: 8px;
    max-width: none;
    padding: 8px 12px calc(8px + env(safe-area-inset-bottom));
    border: none;
    border-top: 1px solid var(--color-border);
    border-radius: 0;
  }

  .settlement-abandon {
    min-height: 44px;
    padding: 0 12px;
  }

  .settlement-right {
    gap: 10px;
  }

  .settlement-summary {
    font-size: var(--text-sm);
  }

  .settlement-count {
    display: none;
  }

  .settlement-amount {
    margin-left: 4px;
    font-size: 18px;
  }

  .settlement-submit {
    min-width: 88px;
    min-height: 44px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .address-option {
    transition: none;
  }
}
</style>
