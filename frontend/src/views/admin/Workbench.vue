<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { getDashboardStats } from '../../api/dashboard'
import type {
  DashboardStatsVO,
  OrderStatusDistributionVO,
  SalesTrendVO,
} from '../../api/dashboard'
import type { StockVO } from '../../api/stock'

const FONT_FAMILY = '"PingFang SC", "Microsoft YaHei", "Noto Sans SC", system-ui, sans-serif'
const TEXT_2 = '#43505A'
const TEXT_3 = '#5F6D77'
const LINE = '#E4E9EB'
const AXIS = '#CBD5D8'
const ACCENT = '#1D4ED8'
const SUCCESS = '#15803D'
const WARNING = '#B45309'
const DANGER = '#B91C1C'

const STATUS_COLORS: Record<number, string> = {
  10: WARNING,
  20: ACCENT,
  30: '#0E7490',
  40: SUCCESS,
  50: '#64748B',
  60: DANGER,
}

const router = useRouter()

const loading = ref(false)
const loadError = ref(false)
const stats = ref<DashboardStatsVO | null>(null)
const updatedAt = ref('')

const salesChartRef = ref<HTMLDivElement | null>(null)
const statusChartRef = ref<HTMLDivElement | null>(null)
const stockChartRef = ref<HTMLDivElement | null>(null)

let salesChart: echarts.ECharts | null = null
let statusChart: echarts.ECharts | null = null
let stockChart: echarts.ECharts | null = null
const instances: echarts.ECharts[] = []
let chartsReady = false
let observer: ResizeObserver | null = null
let resizeFrame = 0

const salesTotal = computed(() =>
  (stats.value?.salesTrend ?? []).reduce((sum, item) => sum + Number(item.amount || 0), 0),
)

const orderTotal = computed(() =>
  (stats.value?.orderStatusDistribution ?? []).reduce(
    (sum, item) => sum + Number(item.count || 0),
    0,
  ),
)

const pendingOrderCount = computed(
  () =>
    (stats.value?.orderStatusDistribution ?? [])
      .filter((item) => item.status === 10)
      .reduce((sum, item) => sum + Number(item.count || 0), 0),
)

const abnormalOrderCount = computed(
  () =>
    (stats.value?.orderStatusDistribution ?? [])
      .filter((item) => item.status === 60)
      .reduce((sum, item) => sum + Number(item.count || 0), 0),
)

const lowStockCount = computed(() => stats.value?.lowStockTop10?.length ?? 0)

const completionRate = computed(() => {
  const rate = Number(stats.value?.agentTaskCompletionRate ?? 0)
  return Math.max(0, Math.min(100, Number.isFinite(rate) ? rate : 0))
})

const completionColor = computed(() => {
  if (completionRate.value >= 80) {
    return SUCCESS
  }
  if (completionRate.value >= 60) {
    return WARNING
  }
  return DANGER
})

const completionAdvice = computed(() => {
  if (!stats.value) {
    return '暂无数据'
  }
  if (completionRate.value >= 80) {
    return '自动处理运行稳定'
  }
  if (completionRate.value >= 60) {
    return '部分任务需人工介入'
  }
  return '建议关注人工审批积压'
})

const completionRingStyle = computed(() => {
  if (!stats.value) {
    return { background: 'var(--color-bg-subtle)' }
  }
  return {
    background: `conic-gradient(${completionColor.value} ${completionRate.value}%, var(--color-bg-subtle) 0)`,
  }
})

const orderStatusRows = computed(() => {
  const total = orderTotal.value || 1
  return (stats.value?.orderStatusDistribution ?? []).map((item) => ({
    status: item.status,
    name: item.statusName,
    count: Number(item.count || 0),
    percent: Math.round((Number(item.count || 0) / total) * 1000) / 10,
    color: statusColor(item.status),
  }))
})

const salesSummary = computed(() => {
  const trend = stats.value?.salesTrend ?? []
  if (!trend.length) {
    return ''
  }
  const amounts = trend.map((item) => Number(item.amount || 0))
  const max = Math.max(...amounts)
  const avg = amounts.reduce((sum, value) => sum + value, 0) / amounts.length
  const maxItem = trend[amounts.indexOf(max)]
  return `日均 ${formatMoney(avg)} · 峰值 ${formatMoney(max)}（${maxItem.date.slice(5)}）`
})

const hasSales = computed(() => (stats.value?.salesTrend?.length ?? 0) > 0)
const hasStatus = computed(() => (stats.value?.orderStatusDistribution?.length ?? 0) > 0)
const hasStock = computed(() => (stats.value?.lowStockTop10?.length ?? 0) > 0)

const kpis = computed(() => [
  {
    label: '近 7 日销售额合计',
    value: stats.value ? formatMoney(salesTotal.value) : '—',
    note: '按日销售额求和',
  },
  {
    label: '订单总数',
    value: stats.value ? String(orderTotal.value) : '—',
    note: stats.value
      ? `待支付 ${pendingOrderCount.value} · 异常 ${abnormalOrderCount.value}`
      : '全部状态订单合计',
  },
  {
    label: '低库存预警 TOP10',
    value: stats.value ? String(lowStockCount.value) : '—',
    note: '统计接口返回的预警条数',
  },
  {
    label: 'Agent 任务完成率',
    value: stats.value ? `${completionRate.value}%` : '—',
    note: '异常处理任务自动完成比例',
  },
])

function formatMoney(value: number) {
  return `¥${Number(value).toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`
}

function formatAxisMoney(value: number) {
  return `¥${Number(value).toLocaleString('zh-CN')}`
}

function statusColor(status: number) {
  return STATUS_COLORS[status] ?? '#64748B'
}

function baseTextStyle() {
  return { fontFamily: FONT_FAMILY, color: TEXT_2 }
}

function buildSalesOption(trend: SalesTrendVO[]): echarts.EChartsOption {
  return {
    textStyle: baseTextStyle(),
    tooltip: {
      trigger: 'axis',
      backgroundColor: '#fff',
      borderColor: LINE,
      textStyle: { color: '#172026' },
      valueFormatter: (value) => formatMoney(Number(value)),
    },
    grid: { left: 8, right: 16, top: 20, bottom: 8, containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: trend.map((item) => item.date.slice(5)),
      axisTick: { show: false },
      axisLine: { lineStyle: { color: AXIS } },
      axisLabel: { color: TEXT_3 },
    },
    yAxis: {
      type: 'value',
      axisLabel: { color: TEXT_3, formatter: (value: number) => formatAxisMoney(value) },
      splitLine: { lineStyle: { color: LINE } },
    },
    series: [
      {
        name: '销售额',
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 6,
        data: trend.map((item) => Number(item.amount)),
        itemStyle: { color: ACCENT },
        lineStyle: { width: 2, color: ACCENT },
        areaStyle: { color: 'rgba(29, 78, 216, 0.10)' },
      },
    ],
  }
}

function buildStatusOption(distribution: OrderStatusDistributionVO[]): echarts.EChartsOption {
  return {
    textStyle: baseTextStyle(),
    tooltip: {
      trigger: 'item',
      backgroundColor: '#fff',
      borderColor: LINE,
      textStyle: { color: '#172026' },
      formatter: '{b}: {c} 单（{d}%）',
    },
    series: [
      {
        name: '订单状态',
        type: 'pie',
        radius: ['58%', '84%'],
        center: ['50%', '50%'],
        avoidLabelOverlap: true,
        label: { show: false },
        labelLine: { show: false },
        itemStyle: { borderRadius: 3, borderColor: '#fff', borderWidth: 2 },
        data: distribution.map((item) => ({
          name: item.statusName,
          value: Number(item.count),
          itemStyle: { color: statusColor(item.status) },
        })),
      },
    ],
  }
}

function buildStockOption(top10: StockVO[]): echarts.EChartsOption {
  const nameMap = new Map(top10.map((item) => [item.skuCode, item.skuName]))
  return {
    textStyle: baseTextStyle(),
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: '#fff',
      borderColor: LINE,
      textStyle: { color: '#172026' },
      formatter: (params: unknown) => {
        const list = params as Array<{ name?: string; value?: number }>
        const first = list?.[0]
        if (!first) {
          return ''
        }
        const code = String(first.name ?? '')
        const fullName = nameMap.get(code) ?? ''
        return `${code} ${fullName}<br/>可用库存：${first.value}`
      },
    },
    grid: { left: 8, right: 40, top: 12, bottom: 8, containLabel: true },
    xAxis: {
      type: 'value',
      name: '可用库存',
      nameTextStyle: { color: TEXT_3 },
      axisLabel: { color: TEXT_3 },
      splitLine: { lineStyle: { color: LINE } },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: top10.map((item) => item.skuCode),
      axisLabel: { color: TEXT_3, width: 76, overflow: 'truncate' },
      axisLine: { lineStyle: { color: AXIS } },
    },
    series: [
      {
        name: '可用库存',
        type: 'bar',
        data: top10.map((item) => Number(item.availableQty)),
        barMaxWidth: 16,
        itemStyle: { color: WARNING, borderRadius: [0, 4, 4, 0] },
        label: {
          show: true,
          position: 'right',
          color: TEXT_2,
          fontSize: 12,
          fontWeight: 600,
        },
      },
    ],
  }
}

function ensureCharts() {
  if (chartsReady) {
    return
  }
  if (salesChartRef.value) {
    salesChart = echarts.init(salesChartRef.value)
    instances.push(salesChart)
  }
  if (statusChartRef.value) {
    statusChart = echarts.init(statusChartRef.value)
    instances.push(statusChart)
  }
  if (stockChartRef.value) {
    stockChart = echarts.init(stockChartRef.value)
    instances.push(stockChart)
  }
  chartsReady = true
}

function renderCharts() {
  const data = stats.value
  if (!data) {
    return
  }
  ensureCharts()
  salesChart?.setOption(buildSalesOption(data.salesTrend ?? []), true)
  statusChart?.setOption(buildStatusOption(data.orderStatusDistribution ?? []), true)
  stockChart?.setOption(buildStockOption(data.lowStockTop10 ?? []), true)
}

function formatNow() {
  const now = new Date()
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`
}

async function loadStats() {
  loading.value = true
  loadError.value = false
  try {
    stats.value = await getDashboardStats()
    updatedAt.value = formatNow()
    await nextTick()
    renderCharts()
  } catch (error) {
    loadError.value = true
    ElMessage.error(error instanceof Error ? error.message : '加载工作台统计失败')
  } finally {
    loading.value = false
  }
}

function goOrdersByStatus(status: number) {
  router.push({ path: '/admin/orders', query: { status: String(status) } })
}

function handleResize() {
  if (resizeFrame) {
    return
  }
  resizeFrame = window.requestAnimationFrame(() => {
    resizeFrame = 0
    instances.forEach((chart) => chart.resize())
  })
}

onMounted(() => {
  window.addEventListener('resize', handleResize)
  observer = new ResizeObserver(handleResize)
  ;[salesChartRef, statusChartRef, stockChartRef].forEach((target) => {
    if (target.value) {
      observer?.observe(target.value)
    }
  })
  loadStats()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  observer?.disconnect()
  observer = null
  if (resizeFrame) {
    window.cancelAnimationFrame(resizeFrame)
    resizeFrame = 0
  }
  instances.forEach((chart) => chart.dispose())
  instances.length = 0
  chartsReady = false
  salesChart = null
  statusChart = null
  stockChart = null
})
</script>

<template>
  <div v-loading="loading && !stats" class="workbench">
    <div class="workbench-toolbar">
      <div class="workbench-heading">
        <h1 class="workbench-title">运营工作台</h1>
        <span class="workbench-tip">
          统计范围：近 7 日 · {{ updatedAt ? `更新于 ${updatedAt}` : '实时统计' }}
        </span>
      </div>
      <el-button size="small" :loading="loading" @click="loadStats">刷新</el-button>
    </div>

    <div v-if="loadError" class="workbench-error" role="alert">
      <span>统计数据加载失败{{ stats ? '，当前展示的仍是上一次结果' : '' }}。</span>
      <button type="button" @click="loadStats">重试</button>
    </div>

    <div class="kpi-grid" aria-label="核心指标">
      <div v-for="item in kpis" :key="item.label" class="kpi-card">
        <span class="kpi-label">{{ item.label }}</span>
        <span class="kpi-value">{{ item.value }}</span>
        <span class="kpi-note">{{ item.note }}</span>
      </div>
    </div>

    <div class="workbench-grid">
      <el-card shadow="never" class="chart-card">
        <template #header>
          <div class="chart-head">
            <span class="chart-title">销售额趋势（近 7 日）</span>
            <span v-if="salesSummary" class="chart-sub">{{ salesSummary }}</span>
          </div>
        </template>
        <div class="chart-wrap">
          <div ref="salesChartRef" class="chart" />
          <div v-if="!loading && !hasSales" class="chart-empty">暂无销售趋势数据</div>
        </div>
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <div class="chart-head">
            <span class="chart-title">订单状态分布</span>
            <router-link class="chart-link" to="/admin/orders">订单管理 ›</router-link>
          </div>
        </template>
        <div class="status-layout">
          <div class="status-chart-wrap">
            <div ref="statusChartRef" class="status-chart" />
            <div v-if="!loading && !hasStatus" class="chart-empty">暂无订单数据</div>
          </div>
          <ul v-if="orderStatusRows.length" class="status-list">
            <li v-for="row in orderStatusRows" :key="row.status">
              <button
                type="button"
                class="status-row"
                :title="`查看${row.name}订单`"
                @click="goOrdersByStatus(row.status)"
              >
                <span class="status-dot" :style="{ background: row.color }" aria-hidden="true"></span>
                <span class="status-name">{{ row.name }}</span>
                <span class="status-count">{{ row.count }} 单</span>
                <span class="status-pct">{{ row.percent }}%</span>
              </button>
            </li>
          </ul>
        </div>
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <div class="chart-head">
            <span class="chart-title">库存预警 TOP10</span>
            <router-link class="chart-link" to="/admin/stocks?lowStock=true">库存管理 ›</router-link>
          </div>
        </template>
        <div class="chart-wrap">
          <div ref="stockChartRef" class="chart chart-tall" />
          <div v-if="!loading && !hasStock" class="chart-empty">暂无库存预警数据</div>
        </div>
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <div class="chart-head">
            <span class="chart-title">Agent 任务完成率</span>
            <router-link class="chart-link" to="/admin/tasks">任务列表 ›</router-link>
          </div>
        </template>
        <div class="completion-body">
          <div class="completion-ring" :style="completionRingStyle">
            <div class="completion-ring-inner">
              <span class="completion-value">{{ stats ? `${completionRate}%` : '—' }}</span>
              <span class="completion-caption">完成率</span>
            </div>
          </div>
          <div class="completion-meta">
            <div class="completion-row">
              <span>统计口径</span>
              <span>异常处理任务自动完成</span>
            </div>
            <div class="completion-row">
              <span>当前判断</span>
              <span
                class="completion-advice"
                :class="{ 'is-warning': completionRate < 80 && completionRate >= 60, 'is-danger': completionRate < 60 && stats }"
              >
                {{ completionAdvice }}
              </span>
            </div>
            <p class="completion-tip">完成率低于 60% 时建议优先检查人工审批队列。</p>
          </div>
        </div>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.workbench {
  min-width: 0;
  overflow-x: hidden;
}

.workbench-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.workbench-heading {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 4px 12px;
  min-width: 0;
}

.workbench-title {
  margin: 0;
  font-size: var(--text-xl);
  font-weight: 700;
  color: var(--color-text-1);
}

.workbench-tip {
  font-size: var(--text-sm);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
}

.workbench-error {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-bottom: 12px;
  padding: 10px 12px;
  border: 1px solid var(--status-danger-border);
  border-radius: var(--radius-sm);
  background: var(--status-danger-bg);
  color: var(--status-danger-fg);
  font-size: var(--text-sm);
}

.workbench-error button {
  min-height: 30px;
  padding: 0 12px;
  border: 1px solid var(--status-danger-border);
  border-radius: var(--radius-sm);
  background: var(--color-bg-surface);
  color: var(--status-danger-fg);
  font-weight: 600;
  cursor: pointer;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  padding: 16px;
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: var(--color-bg-surface);
}

.kpi-label {
  font-size: var(--text-sm);
  color: var(--color-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kpi-value {
  font-size: var(--text-metric);
  line-height: 1.25;
  font-weight: 700;
  color: var(--color-text-1);
  font-variant-numeric: tabular-nums;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kpi-note {
  font-size: var(--text-xs);
  color: var(--color-text-3);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.workbench-grid {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr);
  gap: 16px;
}

.chart-card {
  min-width: 0;
  overflow: hidden;
}

.chart-card :deep(.el-card__body) {
  padding: 12px;
}

.chart-card :deep(.el-card__header) {
  padding: 12px 16px;
}

.chart-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 4px 12px;
  min-width: 0;
}

.chart-title {
  display: block;
  font-size: var(--text-md);
  font-weight: 600;
  color: var(--color-text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chart-sub {
  font-size: var(--text-xs);
  color: var(--color-text-3);
  font-variant-numeric: tabular-nums;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chart-link {
  font-size: var(--text-xs);
  font-weight: 500;
  color: var(--admin-accent);
  text-decoration: none;
  white-space: nowrap;
}

.chart-link:hover {
  text-decoration: underline;
  text-underline-offset: 3px;
}

.chart-wrap {
  position: relative;
}

.chart {
  width: 100%;
  height: 260px;
}

.chart-tall {
  height: 280px;
}

.chart-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.86);
  color: var(--color-text-3);
  font-size: var(--text-sm);
}

/* 订单状态：圆环 + 可点击明细列表 */
.status-layout {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 260px;
  min-width: 0;
}

.status-chart-wrap {
  position: relative;
  flex: 0 0 38%;
  min-width: 112px;
  height: 100%;
}

.status-chart {
  width: 100%;
  height: 100%;
}

.status-list {
  flex: 1;
  min-width: 0;
  max-height: 100%;
  margin: 0;
  padding: 0;
  list-style: none;
  overflow-y: auto;
}

.status-row {
  display: grid;
  grid-template-columns: 8px minmax(0, 1fr) auto auto;
  align-items: center;
  gap: 6px;
  width: 100%;
  min-height: 34px;
  padding: 0 6px;
  border: none;
  border-radius: var(--radius-xs);
  background: transparent;
  font-size: var(--text-xs);
  color: var(--color-text-2);
  text-align: left;
  cursor: pointer;
  transition: background-color var(--dur-fast) var(--ease-out);
}

.status-row:hover {
  background: var(--color-bg-hover);
}

.status-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.status-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--color-text-2);
}

.status-count {
  color: var(--color-text-1);
  font-weight: 600;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.status-pct {
  color: var(--color-text-3);
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
  min-width: 38px;
  text-align: right;
}

/* 完成率紧凑卡片 */
.completion-body {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 16px;
  min-height: 280px;
  padding: 4px 4px 2px;
}

.completion-ring {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 136px;
  height: 136px;
  flex-shrink: 0;
  border-radius: 50%;
}

.completion-ring-inner {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  width: 104px;
  height: 104px;
  border-radius: 50%;
  background: var(--color-bg-surface);
}

.completion-value {
  font-size: 26px;
  line-height: 1.15;
  font-weight: 700;
  color: var(--color-text-1);
  font-variant-numeric: tabular-nums;
}

.completion-caption {
  font-size: var(--text-xs);
  color: var(--color-text-3);
}

.completion-meta {
  width: 100%;
  min-width: 0;
}

.completion-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  padding: 4px 0;
  font-size: var(--text-sm);
  color: var(--color-text-3);
}

.completion-row > span:last-child {
  color: var(--color-text-2);
  text-align: right;
}

.completion-advice.is-warning {
  color: var(--status-warning-fg) !important;
}

.completion-advice.is-danger {
  color: var(--status-danger-fg) !important;
}

.completion-tip {
  margin: 8px 0 0;
  padding-top: 8px;
  border-top: 1px solid var(--color-border);
  font-size: var(--text-xs);
  line-height: 1.6;
  color: var(--color-text-3);
}

@media (max-width: 1200px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 1100px) {
  .status-layout {
    flex-direction: column;
    align-items: stretch;
    height: auto;
  }

  .status-chart-wrap {
    flex-basis: auto;
    width: 100%;
    height: 200px;
  }

  .status-list {
    max-height: 180px;
  }
}

/* 窄屏单列，避免 375px 下出现横向溢出 */
@media (max-width: 900px) {
  .workbench-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .chart {
    height: 240px;
  }

  .chart-tall {
    height: 260px;
  }

  .completion-body {
    min-height: 240px;
  }
}

@media (max-width: 600px) {
  .kpi-grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 10px;
  }

  .kpi-card {
    padding: 12px;
  }

  .kpi-value {
    font-size: 24px;
  }

  .chart {
    height: 220px;
  }

  .chart-tall {
    height: 240px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .status-row {
    transition: none;
  }
}
</style>
