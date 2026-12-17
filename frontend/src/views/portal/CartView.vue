<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteCartItem,
  deleteCartItems,
  listMyCart,
  updateCartItemQuantity,
} from '../../api/portal'
import type { CartItemVO } from '../../api/portal'

const router = useRouter()

const items = ref<CartItemVO[]>([])
const selectedIds = ref<number[]>([])
const loading = ref(false)
const updatingId = ref<number | null>(null)
const deleting = ref(false)
let selectionInitialized = false

const validItems = computed(() => items.value.filter((item) => item.valid))

const allSelected = computed(
  () =>
    validItems.value.length > 0 &&
    validItems.value.every((item) => selectedIds.value.includes(item.id)),
)

const selectedItems = computed(() =>
  validItems.value.filter((item) => selectedIds.value.includes(item.id)),
)

const selectedCount = computed(() =>
  selectedItems.value.reduce((sum, item) => sum + item.quantity, 0),
)

const selectedTotal = computed(() =>
  selectedItems.value
    .reduce((sum, item) => sum + Number(item.subtotal ?? Number(item.price ?? 0) * item.quantity), 0)
    .toFixed(2),
)

const invalidCount = computed(() => items.value.filter((item) => !item.valid).length)

async function loadCart() {
  loading.value = true
  try {
    items.value = await listMyCart()
    const validIdSet = new Set(items.value.filter((item) => item.valid).map((item) => item.id))
    if (!selectionInitialized) {
      selectedIds.value = Array.from(validIdSet)
      selectionInitialized = true
    } else {
      selectedIds.value = selectedIds.value.filter((id) => validIdSet.has(id))
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载购物车失败')
  } finally {
    loading.value = false
  }
}

function toggleSelect(item: CartItemVO, event: Event) {
  if (!item.valid) {
    return
  }
  const checked = (event.target as HTMLInputElement).checked
  if (checked) {
    if (!selectedIds.value.includes(item.id)) {
      selectedIds.value = [...selectedIds.value, item.id]
    }
  } else {
    selectedIds.value = selectedIds.value.filter((id) => id !== item.id)
  }
}

function toggleAll(event: Event) {
  const checked = (event.target as HTMLInputElement).checked
  selectedIds.value = checked ? validItems.value.map((item) => item.id) : []
}

async function changeQuantity(item: CartItemVO, delta: number) {
  if (!item.valid || updatingId.value !== null) {
    return
  }
  const nextQuantity = item.quantity + delta
  if (nextQuantity < 1 || nextQuantity > 99) {
    return
  }
  updatingId.value = item.id
  try {
    await updateCartItemQuantity(item.id, nextQuantity)
    item.quantity = nextQuantity
    if (item.price !== null && item.price !== undefined) {
      item.subtotal = Number((Number(item.price) * nextQuantity).toFixed(2))
    }
    window.dispatchEvent(new CustomEvent('ecops:cart-updated'))
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '修改数量失败')
  } finally {
    updatingId.value = null
  }
}

async function removeItem(item: CartItemVO) {
  try {
    await ElMessageBox.confirm(
      `确认从购物车删除「${item.spuName || item.skuName}」吗？`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteCartItem(item.id)
    items.value = items.value.filter((row) => row.id !== item.id)
    selectedIds.value = selectedIds.value.filter((id) => id !== item.id)
    window.dispatchEvent(new CustomEvent('ecops:cart-updated'))
    ElMessage.success('已从购物车删除')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

async function batchDelete() {
  if (!selectedIds.value.length) {
    ElMessage.warning('请先选择要删除的商品')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认删除已选中的 ${selectedItems.value.length} 件商品吗？`,
      '批量删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  deleting.value = true
  try {
    const ids = [...selectedIds.value]
    await deleteCartItems(ids)
    items.value = items.value.filter((item) => !ids.includes(item.id))
    selectedIds.value = []
    window.dispatchEvent(new CustomEvent('ecops:cart-updated'))
    ElMessage.success('已删除选中商品')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '批量删除失败')
  } finally {
    deleting.value = false
  }
}

function goCheckout() {
  const ids = selectedItems.value.map((item) => item.id)
  if (!ids.length) {
    ElMessage.warning('请先选择要结算的商品')
    return
  }
  router.push({
    path: '/portal/order/confirm',
    query: { from: 'cart', cartItemIds: ids.join(',') },
  })
}

function formatPrice(value: number | null | undefined) {
  return value === null || value === undefined ? '-' : `¥${Number(value).toFixed(2)}`
}

function coverLabel(item: CartItemVO) {
  const text = (item.coverPlaceholder || '').trim()
  if (!text || /^cover[-_\s]?\d+$/i.test(text)) {
    return item.categoryName || item.spuName?.slice(0, 4) || '商品'
  }
  return text
}

onMounted(loadCart)
</script>

<template>
  <div class="cart-page">
    <div class="page-header">
      <div class="page-header-left">
        <el-button link type="primary" @click="router.push('/portal')">‹ 继续购物</el-button>
        <h2 class="page-title">购物车</h2>
      </div>
      <div class="page-header-right">
        <span v-if="items.length" class="header-count">共 {{ items.length }} 件商品</span>
        <el-button link type="primary" @click="loadCart">刷新</el-button>
      </div>
    </div>

    <div v-loading="loading" class="cart-list">
      <el-empty v-if="!loading && !items.length" description="购物车还是空的">
        <el-button type="primary" @click="router.push('/portal')">去逛逛</el-button>
      </el-empty>

      <div v-if="items.length" class="cart-list-head" aria-hidden="true">
        <span></span>
        <span></span>
        <span>商品信息</span>
        <span>单价</span>
        <span>数量</span>
        <span>小计</span>
        <span>操作</span>
      </div>

      <div
        v-for="item in items"
        :key="item.id"
        class="cart-card"
        :class="{ 'is-invalid': !item.valid }"
      >
        <label class="cart-check">
          <input
            type="checkbox"
            :checked="selectedIds.includes(item.id)"
            :disabled="!item.valid"
            @change="toggleSelect(item, $event)"
          />
        </label>

        <div class="cart-cover">{{ coverLabel(item) }}</div>

        <div class="cart-info">
          <div class="cart-name">{{ item.spuName || '商品已失效' }}</div>
          <div class="cart-sku">
            {{ item.skuName }}
            <span v-if="item.specName"> / {{ item.specName }}</span>
          </div>
          <div v-if="!item.valid" class="cart-invalid">
            <el-tag type="info" size="small">{{ item.invalidReason || '商品已失效' }}</el-tag>
          </div>
          <div v-else class="cart-stock">可用库存：{{ item.availableStock ?? 0 }} 件</div>
        </div>

        <div class="cart-controls">
          <div class="cart-price">{{ formatPrice(item.price) }}</div>
          <div class="cart-quantity">
            <button
              type="button"
              class="qty-btn"
              :disabled="!item.valid || item.quantity <= 1 || updatingId === item.id"
              aria-label="减少数量"
              @click="changeQuantity(item, -1)"
            >
              −
            </button>
            <span class="qty-value">{{ item.quantity }}</span>
            <button
              type="button"
              class="qty-btn"
              :disabled="
                !item.valid ||
                item.quantity >= 99 ||
                updatingId === item.id ||
                (item.availableStock !== null && item.quantity >= item.availableStock)
              "
              aria-label="增加数量"
              @click="changeQuantity(item, 1)"
            >
              +
            </button>
          </div>
          <div class="cart-subtotal">{{ formatPrice(item.subtotal) }}</div>
        </div>

        <el-button link type="danger" class="cart-remove" @click="removeItem(item)">
          删除
        </el-button>
      </div>
    </div>

    <div v-if="items.length" class="cart-settlement">
      <div class="settlement-left">
        <label class="select-all">
          <input
            type="checkbox"
            :checked="allSelected"
            :disabled="!validItems.length"
            @change="toggleAll($event)"
          />
          <span>全选</span>
        </label>
        <el-button
          link
          type="danger"
          :disabled="!selectedIds.length || deleting"
          @click="batchDelete"
        >
          删除选中
        </el-button>
        <span v-if="invalidCount" class="invalid-tip">含 {{ invalidCount }} 件失效商品</span>
      </div>
      <div class="settlement-right">
        <div class="settlement-summary">
          <span class="selected-count">已选 {{ selectedCount }} 件</span>
          <span class="total-label">合计</span>
          <span class="total-amount">¥{{ selectedTotal }}</span>
        </div>
        <el-button
          type="primary"
          size="large"
          class="checkout-button"
          :disabled="!selectedItems.length"
          @click="goCheckout"
        >
          去结算
        </el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.cart-page {
  min-width: 0;
  padding-bottom: 100px;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.page-header-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.page-title {
  margin: 0;
  font-size: var(--text-xl);
  font-weight: 700;
  color: var(--color-text-1);
}

.page-header-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.header-count {
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.cart-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 140px;
}

.cart-card {
  display: grid;
  grid-template-columns: 36px 84px minmax(0, 1fr) 90px 124px 100px 56px;
  align-items: center;
  gap: 14px;
  padding: 14px 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.cart-list-head {
  display: grid;
  grid-template-columns: 36px 84px minmax(0, 1fr) 90px 124px 100px 56px;
  align-items: center;
  gap: 14px;
  padding: 0 16px;
  font-size: var(--text-xs);
  color: var(--color-text-3);
}

.cart-list-head span:nth-child(4),
.cart-list-head span:nth-child(6) {
  text-align: right;
}

.cart-list-head span:nth-child(7) {
  text-align: center;
}

.cart-card.is-invalid {
  background: var(--color-bg-subtle);
}

.cart-check {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 36px;
  width: 36px;
  height: 44px;
}

.cart-check input,
.select-all input {
  width: 20px;
  height: 20px;
  accent-color: var(--portal-brand);
  cursor: pointer;
}

.cart-check input:disabled {
  cursor: not-allowed;
}

.cart-cover {
  flex: 0 0 84px;
  width: 84px;
  height: 84px;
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

.cart-info {
  flex: 1;
  min-width: 0;
}

.cart-name {
  font-size: var(--text-md);
  font-weight: 600;
  color: var(--color-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cart-sku {
  margin-top: 4px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cart-invalid {
  margin-top: 6px;
}

.cart-stock {
  margin-top: 6px;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.cart-controls {
  display: contents;
}

.cart-price {
  text-align: right;
  font-size: var(--text-base);
  color: var(--color-text-2);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.cart-quantity {
  display: flex;
  align-items: center;
  justify-self: start;
  overflow: hidden;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius-sm);
  background: var(--color-bg-surface);
}

.qty-btn {
  width: 36px;
  height: 36px;
  border: none;
  background: var(--color-bg-subtle);
  font-size: 18px;
  line-height: 1;
  color: var(--color-text-1);
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.qty-btn:hover:not(:disabled) {
  background: var(--color-border);
}

.qty-btn:disabled {
  color: var(--color-text-disabled);
  cursor: not-allowed;
}

.qty-value {
  min-width: 40px;
  text-align: center;
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
  font-variant-numeric: tabular-nums;
}

.cart-subtotal {
  text-align: right;
  font-size: var(--text-md);
  font-weight: 700;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.cart-remove {
  justify-self: center;
  min-height: 36px;
  padding: 0 4px;
}

.cart-settlement {
  position: fixed;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: var(--z-actionbar);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  max-width: 1200px;
  margin: 0 auto;
  padding: 10px 16px;
  box-sizing: border-box;
  border: 1px solid var(--color-border);
  border-bottom: none;
  border-radius: var(--radius-md) var(--radius-md) 0 0;
  background: var(--color-bg-surface);
  box-shadow: 0 -2px 10px rgba(16, 24, 40, 0.06);
}

.settlement-left {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.select-all {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 44px;
  font-size: var(--text-base);
  color: var(--color-text-2);
  cursor: pointer;
}

.invalid-tip {
  font-size: var(--text-sm);
  color: var(--color-text-3);
  white-space: nowrap;
}

.settlement-right {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-shrink: 0;
}

.settlement-summary {
  display: flex;
  align-items: baseline;
  gap: 8px;
  white-space: nowrap;
}

.selected-count,
.total-label {
  font-size: var(--text-sm);
  color: var(--color-text-2);
}

.total-amount {
  font-size: 22px;
  font-weight: 700;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
}

.checkout-button {
  min-width: 104px;
  min-height: 44px;
}

@media (max-width: 767px) {
  .cart-page {
    padding-bottom: 92px;
  }

  .page-header {
    flex-wrap: wrap;
    gap: 6px 12px;
  }

  .page-title {
    font-size: var(--text-lg);
  }

  .page-header :deep(.el-button.is-link) {
    min-height: 44px;
  }

  .cart-list-head {
    display: none;
  }

  .cart-card {
    position: relative;
    display: grid;
    grid-template-columns: 32px 70px minmax(0, 1fr);
    grid-template-areas:
      'check cover info'
      'controls controls controls';
    align-items: start;
    gap: 10px;
    padding: 12px;
  }

  .cart-controls {
    display: flex;
    align-items: center;
    flex-direction: row;
    gap: 8px;
  }

  .cart-check {
    grid-area: check;
    flex: none;
    width: 32px;
    height: 70px;
  }

  .cart-cover {
    grid-area: cover;
    flex: none;
    width: 70px;
    height: 70px;
  }

  .cart-info {
    grid-area: info;
    padding-right: 42px;
    padding-top: 2px;
  }

  .cart-remove {
    position: absolute;
    top: 2px;
    right: 2px;
    min-height: 44px;
    padding: 0 8px;
  }

  .cart-controls {
    grid-area: controls;
    width: 100%;
    justify-content: space-between;
    gap: 8px;
    padding-left: 42px;
    box-sizing: border-box;
  }

  .cart-remove {
    justify-self: auto;
  }

  .cart-price {
    width: auto;
    text-align: left;
  }

  .cart-subtotal {
    width: auto;
  }

  .qty-btn {
    width: 44px;
    height: 44px;
  }

  .qty-value {
    min-width: 34px;
  }

  .cart-settlement {
    bottom: calc(56px + env(safe-area-inset-bottom));
    flex-wrap: wrap;
    gap: 8px;
    max-width: none;
    padding: 8px 12px;
    border-radius: 0;
    border-right: none;
    border-left: none;
  }

  .settlement-left {
    gap: 10px;
  }

  .invalid-tip {
    display: none;
  }

  .cart-settlement :deep(.el-button.is-link) {
    min-height: 44px;
  }

  .settlement-right {
    flex: 1;
    justify-content: flex-end;
    gap: 10px;
  }

  .selected-count {
    display: none;
  }

  .total-amount {
    font-size: 18px;
  }

  .checkout-button {
    min-width: 88px;
    min-height: 44px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .qty-btn {
    transition: none;
  }
}
</style>
