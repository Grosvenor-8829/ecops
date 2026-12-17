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
</template>

<style scoped>
.messages-page {
  max-width: 820px;
  margin: 0 auto;
  min-width: 0;
  --el-color-primary: #ff5000;
  --el-color-primary-light-3: #ff7a33;
  --el-color-primary-light-5: #ffa366;
  --el-color-primary-light-7: #ffc199;
  --el-color-primary-light-8: #ffd1b3;
  --el-color-primary-light-9: #fff0e6;
  --el-color-primary-dark-2: #cc4000;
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
  font-size: 18px;
  color: #303133;
}

.unread-summary {
  font-size: 12px;
  color: #ff5000;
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
  padding: 6px 14px;
  border: 1px solid #ebeef5;
  border-radius: 999px;
  background: #f7f8fa;
  font-size: 13px;
  color: #606266;
  cursor: pointer;
}

.category-tab.is-active {
  border-color: #ff5000;
  background: #fff0e6;
  color: #ff5000;
  font-weight: 600;
}

.tab-count {
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 8px;
  background: #ff4d4f;
  color: #fff;
  font-size: 10px;
  line-height: 16px;
  text-align: center;
  box-sizing: border-box;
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
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #fff;
  text-align: left;
  cursor: pointer;
  box-sizing: border-box;
  transition: box-shadow 0.2s, border-color 0.2s;
}

.message-card:hover {
  border-color: #ffc199;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
}

.message-card.is-unread {
  background: #fffcf9;
  border-color: #ffd9c2;
}

.message-type {
  flex: 0 0 52px;
  padding: 4px 0;
  border-radius: 6px;
  font-size: 12px;
  text-align: center;
  white-space: nowrap;
}

.type-order {
  background: #fff0e6;
  color: #ff5000;
}

.type-coupon {
  background: #fef3e2;
  color: #d48806;
}

.type-system {
  background: #f0f5ff;
  color: #3b6fd4;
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
  background: #ff4d4f;
}

.message-title {
  font-size: 14px;
  font-weight: 600;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.message-content {
  font-size: 13px;
  line-height: 1.6;
  color: #606266;
  word-break: break-word;
}

.message-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 2px;
}

.message-time {
  font-size: 12px;
  color: #c0c4cc;
}

.message-link {
  font-size: 12px;
  color: #ff5000;
  white-space: nowrap;
}

.load-more {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 52px;
  margin-top: 8px;
}

.load-end {
  font-size: 12px;
  color: #c0c4cc;
}

@media (max-width: 600px) {
  .page-header {
    align-items: flex-start;
  }

  .message-card {
    gap: 10px;
    padding: 12px;
  }

  .message-type {
    flex-basis: 46px;
    font-size: 11px;
  }

  .message-title {
    font-size: 13px;
  }

  .message-content {
    font-size: 12px;
  }
}
</style>
