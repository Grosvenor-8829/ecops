<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  getUnreadMessageCount,
  markAllMessagesRead,
  markMessageRead,
  pageMyMessages,
} from '../../api/portal'
import type { MessageUnreadVO, MessageVO } from '../../api/portal'
import AccountShell from '../../components/AccountShell.vue'

interface CategoryTab {
  key: string
  label: string
}

const PAGE_SIZE = 10

const categories: CategoryTab[] = [
  { key: '', label: '全部' },
  { key: 'ORDER', label: '订单' },
  { key: 'COUPON', label: '优惠券' },
  { key: 'SYSTEM', label: '系统' },
]

const router = useRouter()

const messages = ref<MessageVO[]>([])
const total = ref(0)
const pageNum = ref(1)
const category = ref('')
const loading = ref(false)
const loadingMore = ref(false)
const markingAll = ref(false)
const unread = ref<MessageUnreadVO>({
  total: 0,
  orderCount: 0,
  couponCount: 0,
  systemCount: 0,
})

const hasMore = computed(() => messages.value.length < total.value)

function categoryUnread(key: string) {
  if (key === '') {
    return unread.value.total ?? 0
  }
  if (key === 'ORDER') {
    return unread.value.orderCount ?? 0
  }
  if (key === 'COUPON') {
    return unread.value.couponCount ?? 0
  }
  if (key === 'SYSTEM') {
    return unread.value.systemCount ?? 0
  }
  return 0
}

function typeLabel(type: string) {
  if (type === 'ORDER') {
    return '订单'
  }
  if (type === 'COUPON') {
    return '优惠券'
  }
  return '系统'
}

function typeClass(type: string) {
  if (type === 'ORDER') {
    return 'type-order'
  }
  if (type === 'COUPON') {
    return 'type-coupon'
  }
  return 'type-system'
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '-'
}

async function loadUnread() {
  try {
    unread.value = await getUnreadMessageCount()
  } catch {
    // 未读数加载失败不阻塞消息列表
  }
}

async function loadMessages(reset: boolean) {
  if (reset) {
    pageNum.value = 1
    loading.value = true
  } else {
    loadingMore.value = true
  }
  try {
    const result = await pageMyMessages({
      pageNum: pageNum.value,
      pageSize: PAGE_SIZE,
      category: category.value || undefined,
    })
    messages.value = reset ? result.records : [...messages.value, ...result.records]
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载消息失败')
    if (reset) {
      messages.value = []
      total.value = 0
    }
  } finally {
    loading.value = false
    loadingMore.value = false
  }
}

function selectCategory(key: string) {
  if (category.value === key) {
    return
  }
  category.value = key
  loadMessages(true)
}

function loadMore() {
  if (loading.value || loadingMore.value || !hasMore.value) {
    return
  }
  pageNum.value += 1
  loadMessages(false)
}

async function reloadAll() {
  await Promise.all([loadUnread(), loadMessages(true)])
}

async function openMessage(message: MessageVO) {
  if (message.isRead !== 1) {
    try {
      await markMessageRead(message.id)
      message.isRead = 1
      message.readAt = new Date().toISOString()
      window.dispatchEvent(new CustomEvent('ecops:unread-updated'))
      await loadUnread()
    } catch (error) {
      ElMessage.error(error instanceof Error ? error.message : '标记消息已读失败')
    }
  }
  if (message.targetPath) {
    router.push(message.targetPath)
  }
}

async function handleMarkAll() {
  if (!unread.value.total) {
    return
  }
  markingAll.value = true
  try {
    const updated = await markAllMessagesRead()
    messages.value = messages.value.map((message) => ({
      ...message,
      isRead: 1,
      readAt: message.readAt ?? new Date().toISOString(),
    }))
    window.dispatchEvent(new CustomEvent('ecops:unread-updated'))
    await loadUnread()
    ElMessage.success(updated > 0 ? `已标记 ${updated} 条消息为已读` : '暂无未读消息')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '全部已读失败')
  } finally {
    markingAll.value = false
  }
}

onMounted(() => {
  loadUnread()
  loadMessages(true)
})
</script>

<template>
  <AccountShell>
  <div class="messages-page">
    <div class="page-header">
      <div class="page-header-left">
        <h2 class="page-title">消息中心</h2>
        <span v-if="unread.total > 0" class="unread-summary">{{ unread.total }} 条未读</span>
      </div>
      <div class="page-header-right">
        <el-button link type="primary" @click="reloadAll">刷新</el-button>
        <el-button
          size="small"
          :disabled="!unread.total"
          :loading="markingAll"
          @click="handleMarkAll"
        >
          全部已读
        </el-button>
      </div>
    </div>

    <div class="category-tabs" role="tablist" aria-label="消息分类">
      <button
        v-for="tab in categories"
        :key="tab.key"
        type="button"
        role="tab"
        class="category-tab"
        :class="{ 'is-active': category === tab.key }"
        @click="selectCategory(tab.key)"
      >
        {{ tab.label }}
        <span v-if="categoryUnread(tab.key) > 0" class="tab-count">
          {{ categoryUnread(tab.key) }}
        </span>
      </button>
    </div>

    <div v-loading="loading" class="message-list">
      <el-empty v-if="!loading && !messages.length" description="暂无消息">
        <el-button type="primary" @click="router.push('/portal')">去逛逛</el-button>
      </el-empty>

      <button
        v-for="message in messages"
        :key="message.id"
        type="button"
        class="message-card"
        :class="{ 'is-unread': message.isRead !== 1 }"
        @click="openMessage(message)"
      >
        <span class="message-type" :class="typeClass(message.messageType)">
          {{ typeLabel(message.messageType) }}
        </span>
        <span class="message-main">
          <span class="message-title-row">
            <span v-if="message.isRead !== 1" class="unread-dot"></span>
            <span class="message-title">{{ message.title }}</span>
          </span>
          <span class="message-content">{{ message.content }}</span>
          <span class="message-footer">
            <span class="message-time">{{ formatTime(message.createdAt) }}</span>
            <span v-if="message.targetPath" class="message-link">查看详情 ›</span>
          </span>
        </span>
      </button>
    </div>

    <div v-if="messages.length" class="load-more">
      <el-button v-if="hasMore" :loading="loadingMore" @click="loadMore">加载更多</el-button>
      <span v-else class="load-end">已显示全部消息</span>
    </div>
  </div>
  </AccountShell>
</template>

<style scoped>
.messages-page {
  min-width: 0;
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
  align-items: baseline;
  gap: 10px;
  min-width: 0;
}

.page-title {
  margin: 0;
  font-size: var(--text-xl);
  font-weight: 700;
  color: var(--color-text-1);
}

.unread-summary {
  font-size: var(--text-sm);
  font-weight: 600;
  color: var(--portal-brand-ink);
  font-variant-numeric: tabular-nums;
}

.page-header-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.category-tabs {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
  overflow-x: auto;
  scrollbar-width: none;
}

.category-tabs::-webkit-scrollbar {
  display: none;
}

.category-tab {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
  min-height: 36px;
  padding: 0 14px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-pill);
  background: var(--color-bg-surface);
  font-size: var(--text-sm);
  font-weight: 500;
  color: var(--color-text-2);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.category-tab:hover {
  color: var(--portal-brand-ink);
  border-color: var(--portal-brand-border);
}

.category-tab.is-active {
  border-color: var(--portal-brand);
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
  font-weight: 600;
}

.tab-count {
  min-width: 17px;
  height: 17px;
  padding: 0 4px;
  border-radius: var(--radius-pill);
  background: var(--status-danger-fg);
  color: #fff;
  font-size: 10px;
  font-weight: 600;
  line-height: 17px;
  text-align: center;
  box-sizing: border-box;
  font-variant-numeric: tabular-nums;
}

.message-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 140px;
}

.message-card {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  width: 100%;
  padding: 14px 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
  text-align: left;
  cursor: pointer;
  box-sizing: border-box;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out);
}

.message-card:hover {
  border-color: var(--color-border-strong);
  box-shadow: var(--shadow-sm);
}

.message-card.is-unread {
  border-color: var(--portal-brand-border);
  background: #fbfefe;
}

.message-type {
  flex: 0 0 52px;
  padding: 4px 0;
  border-radius: var(--radius-xs);
  font-size: var(--text-xs);
  font-weight: 600;
  text-align: center;
  white-space: nowrap;
}

.type-order {
  background: var(--portal-brand-soft);
  color: var(--portal-brand-ink);
}

.type-coupon {
  background: var(--status-warning-bg);
  color: var(--status-warning-fg);
}

.type-system {
  background: var(--status-info-bg);
  color: var(--status-info-fg);
}

.message-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.message-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.unread-dot {
  flex: 0 0 7px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--portal-brand);
}

.message-title {
  font-size: var(--text-base);
  font-weight: 600;
  color: var(--color-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.message-content {
  font-size: var(--text-sm);
  line-height: 1.6;
  color: var(--color-text-2);
  overflow-wrap: anywhere;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  overflow: hidden;
}

.message-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 2px;
}

.message-time {
  font-size: var(--text-xs);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

.message-link {
  font-size: var(--text-xs);
  font-weight: 600;
  color: var(--portal-brand-ink);
  white-space: nowrap;
}

.load-more {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 52px;
  margin-top: 8px;
}

.load-more .el-button {
  min-height: 44px;
}

.load-end {
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

@media (max-width: 600px) {
  .page-header {
    align-items: flex-start;
    flex-wrap: wrap;
    gap: 8px;
  }

  .page-title {
    font-size: var(--text-lg);
  }

  .page-header :deep(.el-button) {
    min-height: 44px;
  }

  .category-tab {
    min-height: 44px;
  }

  .message-card {
    gap: 10px;
    padding: 12px;
  }

  .message-type {
    flex-basis: 46px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .category-tab,
  .message-card {
    transition: none;
  }
}
</style>
