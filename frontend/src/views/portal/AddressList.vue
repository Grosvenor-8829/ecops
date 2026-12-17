<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createMyAddress,
  deleteMyAddress,
  listMyAddresses,
  setDefaultAddress,
  updateMyAddress,
} from '../../api/portal'
import type { UserAddressPayload, UserAddressVO } from '../../api/portal'
import AccountShell from '../../components/AccountShell.vue'

const router = useRouter()

const addresses = ref<UserAddressVO[]>([])
const loading = ref(false)
const submitting = ref(false)
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)

const form = reactive({
  receiverName: '',
  receiverPhone: '',
  receiverAddress: '',
  isDefault: false,
})

async function loadAddresses() {
  loading.value = true
  try {
    addresses.value = await listMyAddresses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载收货地址失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.receiverName = ''
  form.receiverPhone = ''
  form.receiverAddress = ''
  form.isDefault = false
  dialogVisible.value = true
}

function openEdit(address: UserAddressVO) {
  editingId.value = address.id
  form.receiverName = address.receiverName
  form.receiverPhone = address.receiverPhone
  form.receiverAddress = address.receiverAddress
  form.isDefault = address.isDefault === 1
  dialogVisible.value = true
}

async function submitAddress() {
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
  const payload: UserAddressPayload = {
    receiverName,
    receiverPhone,
    receiverAddress,
    isDefault: form.isDefault ? 1 : 0,
  }
  submitting.value = true
  try {
    if (editingId.value === null) {
      await createMyAddress(payload)
      ElMessage.success('地址新增成功')
    } else {
      await updateMyAddress(editingId.value, payload)
      ElMessage.success('地址更新成功')
    }
    dialogVisible.value = false
    await loadAddresses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存地址失败')
  } finally {
    submitting.value = false
  }
}

async function handleSetDefault(address: UserAddressVO) {
  try {
    await setDefaultAddress(address.id)
    ElMessage.success('已设为默认地址')
    await loadAddresses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '设置默认地址失败')
  }
}

async function handleDelete(address: UserAddressVO) {
  try {
    await ElMessageBox.confirm(
      `确认删除「${address.receiverName} / ${address.receiverPhone}」这条收货地址吗？`,
      '删除确认',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteMyAddress(address.id)
    ElMessage.success('地址已删除')
    await loadAddresses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除地址失败')
  }
}

onMounted(loadAddresses)
</script>

<template>
  <AccountShell>
  <div class="address-page">
    <div class="page-header">
      <div class="page-header-left">
        <el-button link type="primary" class="back-link" @click="router.push('/portal/profile')">‹ 返回个人中心</el-button>
        <h2 class="page-title">收货地址管理</h2>
      </div>
      <el-button type="primary" @click="openCreate">新增地址</el-button>
    </div>

    <div v-loading="loading" class="address-list">
      <el-empty v-if="!loading && !addresses.length" description="还没有收货地址">
        <el-button type="primary" @click="openCreate">添加第一个地址</el-button>
      </el-empty>

      <div v-for="address in addresses" :key="address.id" class="address-card">
        <div class="address-main">
          <div class="address-top">
            <span class="receiver-name">{{ address.receiverName }}</span>
            <span class="receiver-phone">{{ address.receiverPhone }}</span>
            <span v-if="address.isDefault === 1" class="default-badge">默认</span>
          </div>
          <div class="address-detail">{{ address.receiverAddress }}</div>
        </div>
        <div class="address-actions">
          <el-button
            v-if="address.isDefault !== 1"
            link
            type="primary"
            @click="handleSetDefault(address)"
          >
            设为默认
          </el-button>
          <el-button link type="primary" @click="openEdit(address)">编辑</el-button>
          <el-button link type="danger" @click="handleDelete(address)">删除</el-button>
        </div>
      </div>
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId === null ? '新增收货地址' : '编辑收货地址'"
      width="min(480px, 92vw)"
    >
      <el-form label-position="top">
        <el-form-item label="收货人" required>
          <el-input v-model="form.receiverName" maxlength="50" show-word-limit placeholder="请输入收货人姓名" />
        </el-form-item>
        <el-form-item label="手机号" required>
          <el-input v-model="form.receiverPhone" maxlength="11" placeholder="请输入 11 位手机号" />
        </el-form-item>
        <el-form-item label="收货地址" required>
          <el-input
            v-model="form.receiverAddress"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请输入详细收货地址"
          />
        </el-form-item>
        <el-form-item label="设为默认地址">
          <el-switch v-model="form.isDefault" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAddress">保存</el-button>
      </template>
    </el-dialog>
  </div>
  </AccountShell>
</template>

<style scoped>
.address-page {
  min-width: 0;
}

.back-link {
  display: none;
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-bottom: 14px;
}

.page-header-left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  min-width: 0;
}

.page-title {
  margin: 0;
  font-size: var(--text-xl);
  font-weight: 700;
  color: var(--color-text-1);
}

.address-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  min-height: 120px;
}

.address-card {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 12px;
  min-width: 0;
  padding: 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.address-main {
  flex: 1;
  min-width: 0;
}

.address-top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 6px;
}

.receiver-name {
  font-size: var(--text-md);
  font-weight: 600;
  color: var(--color-text-1);
}

.receiver-phone {
  font-size: var(--text-sm);
  color: var(--color-text-2);
  font-variant-numeric: tabular-nums;
}

.default-badge {
  padding: 1px 8px;
  border-radius: var(--radius-xs);
  background: var(--portal-brand-soft);
  border: 1px solid var(--portal-brand-border);
  color: var(--portal-brand-ink);
  font-size: var(--text-xs);
  font-weight: 600;
  line-height: 1.6;
}

.address-detail {
  font-size: var(--text-base);
  line-height: 1.6;
  color: var(--color-text-2);
  overflow-wrap: anywhere;
}

.address-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-shrink: 0;
  gap: 2px;
  padding-top: 8px;
  border-top: 1px solid var(--color-border);
}

.address-actions :deep(.el-button.is-link) {
  min-height: 36px;
  padding: 0 6px;
}

.address-page :deep(.el-input__wrapper) {
  min-height: 40px;
  border-radius: var(--radius-sm);
}

.address-page :deep(.el-dialog) {
  border-radius: var(--radius-lg);
}

.address-page :deep(.el-dialog__header) {
  margin-right: 0;
  padding: 16px 20px 12px;
  border-bottom: 1px solid var(--color-border);
}

.address-page :deep(.el-dialog__body) {
  padding: 16px 20px;
}

.address-page :deep(.el-dialog__footer) {
  padding: 12px 20px 16px;
  border-top: 1px solid var(--color-border);
}

.address-page :deep(.el-dialog__footer .el-button) {
  min-height: 40px;
}

@media (max-width: 900px) {
  .address-list {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 767px) {
  .back-link {
    display: inline-flex;
  }
}

@media (max-width: 600px) {
  .page-header :deep(.el-button.is-link) {
    min-height: 44px;
  }

  .page-title {
    font-size: var(--text-lg);
  }

  .address-card {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
    padding: 12px;
  }

  .address-actions {
    justify-content: flex-end;
    padding-top: 6px;
    border-top: 1px solid var(--color-border);
  }

  .address-actions :deep(.el-button.is-link) {
    min-height: 44px;
    padding: 0 8px;
  }

  .address-page :deep(.el-input__wrapper) {
    min-height: 44px;
  }

  .address-page :deep(.el-dialog__header) {
    padding: 14px 16px 10px;
  }

  .address-page :deep(.el-dialog__body) {
    padding: 14px 16px;
  }

  .address-page :deep(.el-dialog__footer) {
    padding: 10px 16px 14px;
  }

  .address-page :deep(.el-dialog__footer .el-button) {
    min-height: 44px;
  }
}
</style>
