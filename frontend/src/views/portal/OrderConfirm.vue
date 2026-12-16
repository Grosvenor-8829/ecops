<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { createPortalOrder, getPortalProductDetail, listMyAddresses } from '../../api/portal'
import type { PortalProductDetailVO, PortalSkuVO, UserAddressVO } from '../../api/portal'

const route = useRoute()
const router = useRouter()

const detail = ref<PortalProductDetailVO | null>(null)
const sku = ref<PortalSkuVO | null>(null)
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

const totalAmount = computed(() => {
  if (!sku.value) {
    return '0.00'
  }
  return (Number(sku.value.price) * quantity.value).toFixed(2)
})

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
  loading.value = true
  try {
    detail.value = await getPortalProductDetail(spuId)
    sku.value = detail.value.skus.find((item) => item.id === skuId) ?? null
    if (!sku.value) {
      ElMessage.error('所选规格已下架，请重新选择')
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载商品信息失败')
  } finally {
    loading.value = false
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

async function submitOrder() {
  if (!detail.value || !sku.value) {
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
  submitting.value = true
  try {
    const orderId = await createPortalOrder({
      skuId: sku.value.id,
      quantity: quantity.value,
      receiverName,
      receiverPhone,
      receiverAddress,
    })
    ElMessage.success(`下单成功，订单ID：${orderId}`)
    router.replace('/portal/orders')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '下单失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

function formatPrice(value: number) {
  return `¥${Number(value).toFixed(2)}`
}

onMounted(() => {
  loadProduct()
  loadAddresses()
})
</script>

<template>
  <div v-loading="loading" class="order-confirm">
    <template v-if="detail && sku">
      <el-card class="product-card" shadow="never">
        <div class="product-image">{{ detail.coverPlaceholder || '商品' }}</div>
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

        <el-form label-position="top">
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
          @click="submitOrder"
        >
          提交订单
        </el-button>
      </div>
    </template>

    <el-empty v-else-if="!loading" description="商品信息不可用，请重新选择商品">
      <el-button type="primary" @click="router.push('/portal')">返回商城</el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.order-confirm {
  --el-color-primary: #ff5000;
  --el-color-primary-light-3: #ff7a33;
  --el-color-primary-light-5: #ffa366;
  --el-color-primary-light-7: #ffc199;
  --el-color-primary-light-8: #ffd1b3;
  --el-color-primary-light-9: #fff0e6;
  --el-color-primary-dark-2: #cc4000;

  min-width: 0;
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
  flex: 0 0 140px;
  width: 140px;
  height: 140px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 6px;
  background: linear-gradient(135deg, #fff1e8 0%, #ffe0cc 100%);
  font-size: 13px;
  color: #d97a4a;
  padding: 0 8px;
  box-sizing: border-box;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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

.section-title {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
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
  margin-bottom: 8px;
}

.address-picker-title {
  font-size: 13px;
  color: #606266;
}

.address-option-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.address-option {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  width: 100%;
  padding: 10px 12px;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  background: #fff;
  cursor: pointer;
  text-align: left;
  box-sizing: border-box;
}

.address-option.is-active {
  border-color: #ff5000;
  background: #fff4ec;
}

.address-option-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.address-option-name {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
}

.address-option-phone {
  font-size: 13px;
  color: #606266;
}

.address-option-detail {
  font-size: 12px;
  line-height: 1.5;
  color: #909399;
  word-break: break-word;
}

.address-empty-tip {
  margin-bottom: 14px;
  font-size: 13px;
  color: #909399;
}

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

.settlement-submit {
  min-width: 96px;
  min-height: 44px;
}

@media (max-width: 767px) {
  .product-card :deep(.el-card__body) {
    flex-direction: column;
    padding: 12px;
  }

  .product-image {
    width: 100%;
    height: 180px;
    flex: none;
  }

  .quantity-row {
    margin-top: 8px;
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
