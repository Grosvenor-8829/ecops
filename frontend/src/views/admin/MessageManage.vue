<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listMessageRecipients, pageAdminMessages, sendAdminMessage } from '../../api/message'
import type { AdminMessageVO } from '../../api/message'
import type { AuthUser } from '../../api/auth'

const TYPE_MAP: Record<string, string> = {
  ORDER: '订单消息',
  COUPON: '优惠券消息',
  SYSTEM: '系统消息',
}

const recipients = ref<AuthUser[]>([])
const loadingRecipients = ref(false)
const history = ref<AdminMessageVO[]>([])
const historyTotal = ref(0)
const historyPage = ref(1)
const historySize = ref(10)
const loadingHistory = ref(false)
const sending = ref(false)

const form = reactive({
  targetMode: 'selected' as 'selected' | 'all',
  userIds: [] as number[],
  messageType: 'SYSTEM',
  title: '',
  content: '',
  targetPath: '',
})

const recipientCount = computed(() => recipients.value.length)

async function loadRecipients() {
  loadingRecipients.value = true
  try {
    recipients.value = await listMessageRecipients()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载接收用户失败')
  } finally {
    loadingRecipients.value = false
  }
}

async function loadHistory() {
  loadingHistory.value = true
  try {
    const result = await pageAdminMessages({
      pageNum: historyPage.value,
      pageSize: historySize.value,
    })
    history.value = result.records
    historyTotal.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载发送记录失败')
  } finally {
    loadingHistory.value = false
  }
}

function handleHistoryPageChange(page: number) {
  historyPage.value = page
  loadHistory()
}

function handleHistorySizeChange(size: number) {
  historySize.value = size
  historyPage.value = 1
  loadHistory()
}

async function submitSend() {
  const title = form.title.trim()
  const content = form.content.trim()
  const targetPath = form.targetPath.trim()
  if (form.targetMode === 'selected' && !form.userIds.length) {
    ElMessage.warning('请选择接收用户')
    return
  }
  if (!title) {
    ElMessage.warning('请输入消息标题')
    return
  }
  if (!content) {
    ElMessage.warning('请输入消息内容')
    return
  }
  if (targetPath && !targetPath.startsWith('/')) {
    ElMessage.warning('跳转路径需以 / 开头')
    return
  }
  sending.value = true
  try {
    const sent = await sendAdminMessage({
      userIds: form.targetMode === 'selected' ? form.userIds : undefined,
      sendToAllUsers: form.targetMode === 'all',
      title,
      content,
      messageType: form.messageType,
      targetPath: targetPath || undefined,
    })
    ElMessage.success(`发送成功，共发送 ${sent} 条消息`)
    form.title = ''
    form.content = ''
    form.targetPath = ''
    historyPage.value = 1
    await loadHistory()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发送消息失败')
  } finally {
    sending.value = false
  }
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-'
}

onMounted(() => {
  loadRecipients()
  loadHistory()
})
</script>

<template>
  <div class="message-admin">
    <el-card shadow="never" class="send-card">
      <template #header>
        <div class="card-header">
          <span class="card-title">发送消息</span>
          <span class="card-hint">仅会写入用户消息中心，不影响订单/库存/支付</span>
        </div>
      </template>

      <el-form label-width="100px" class="send-form">
        <el-form-item label="接收对象" required>
          <el-radio-group v-model="form.targetMode">
            <el-radio value="selected">指定用户</el-radio>
            <el-radio value="all">全部普通用户</el-radio>
          </el-radio-group>
        </el-form-item>

        <el-form-item v-if="form.targetMode === 'selected'" label="选择用户" required>
          <el-select
            v-model="form.userIds"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            :loading="loadingRecipients"
            placeholder="请选择接收用户"
            style="width: 100%"
          >
            <el-option
              v-for="user in recipients"
              :key="user.id"
              :label="`${user.nickname || user.username}（${user.username}）`"
              :value="user.id"
            />
          </el-select>
          <div class="form-tip">当前可选普通用户 {{ recipientCount }} 人</div>
        </el-form-item>
        <el-form-item v-else label="接收范围">
          <span class="all-hint">
            将发送给全部启用状态的普通用户（当前共 {{ recipientCount }} 人）
          </span>
        </el-form-item>

        <el-form-item label="消息类型" required>
          <el-select v-model="form.messageType" style="width: 220px">
            <el-option label="系统消息" value="SYSTEM" />
            <el-option label="订单消息" value="ORDER" />
            <el-option label="优惠券消息" value="COUPON" />
          </el-select>
        </el-form-item>

        <el-form-item label="消息标题" required>
          <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="请输入消息标题" />
        </el-form-item>

        <el-form-item label="消息内容" required>
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="请输入消息内容"
          />
        </el-form-item>

        <el-form-item label="跳转路径">
          <el-input
            v-model="form.targetPath"
            maxlength="255"
            placeholder="可选，如 /portal/orders、/portal/coupons；需以 / 开头"
          />
        </el-form-item>

        <el-form-item>
          <el-button type="primary" :loading="sending" @click="submitSend">发送消息</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never" class="history-card">
      <template #header>
        <div class="card-header">
          <span class="card-title">手动发送记录</span>
          <el-button size="small" @click="loadHistory">刷新</el-button>
        </div>
      </template>

      <el-table v-loading="loadingHistory" :data="history" stripe style="width: 100%">
        <el-table-column label="接收用户" width="170">
          <template #default="{ row }">
            <div class="recipient-name">{{ row.nickname || row.username || `用户#${row.userId}` }}</div>
            <div class="recipient-username">{{ row.username || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="110">
          <template #default="{ row }">
            <el-tag size="small" type="info">{{ TYPE_MAP[row.messageType] || row.messageType }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="150" show-overflow-tooltip />
        <el-table-column prop="content" label="内容" min-width="240" show-overflow-tooltip />
        <el-table-column prop="targetPath" label="跳转路径" width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.targetPath || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.isRead === 1 ? 'success' : 'warning'" size="small">
              {{ row.isRead === 1 ? '已读' : '未读' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="发送时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
      </el-table>

      <div class="pagination-bar">
        <el-pagination
          :current-page="historyPage"
          :page-size="historySize"
          :page-sizes="[10, 20, 50]"
          :total="historyTotal"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="handleHistoryPageChange"
          @size-change="handleHistorySizeChange"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.message-admin {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.card-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--color-text-1);
}

.card-hint {
  font-size: 12px;
  color: var(--color-text-3);
}

.send-form {
  max-width: 820px;
}

.form-tip {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--color-text-3);
}

.all-hint {
  font-size: 13px;
  color: var(--color-text-2);
}

.recipient-name {
  font-size: 13px;
  color: var(--color-text-1);
}

.recipient-username {
  margin-top: 2px;
  font-size: 12px;
  color: var(--color-text-3);
}

.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
