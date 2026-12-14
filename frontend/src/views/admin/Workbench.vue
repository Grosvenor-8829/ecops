<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { getDashboardStats } from '../../api/dashboard'
import type {
  DashboardStatsVO,
  OrderStatusDistributionVO,
  SalesTrendVO,
} from '../../api/dashboard'
import type { StockVO } from '../../api/stock'

const loading = ref(false)
const stats = ref<DashboardStatsVO | null>(null)

const salesChartRef = ref<HTMLDivElement | null>(null)
const statusChartRef = ref<HTMLDivElement | null>(null)
const stockChartRef = ref<HTMLDivElement | null>(null)
const gaugeChartRef = ref<HTMLDivElement | null>(null)

let salesChart: echarts.ECharts | null = null
let statusChart: echarts.ECharts | null = null
let stockChart: echarts.ECharts | null = null
let gaugeChart: echarts.ECharts | null = null
const instances: echarts.ECharts[] = []
let chartsReady = false
let observer: ResizeObserver | null = null
let resizeFrame = 0

function buildSalesOption(trend: SalesTrendVO[]): echarts.EChartsOption {
  return {
    tooltip: {
      trigger: 'axis',
      valueFormatter: (value) => `¥${String(value)}`,
    },
    grid: { left: 8, right: 16, top: 24, bottom: 8, containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: trend.map((item) => item.date.slice(5)),
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      axisLabel: { formatter: '¥{value}' },
    },
    series: [
      {
        name: '销售额',
        type: 'line',
        smooth: true,
        symbolSize: 6,
        data: trend.map((item) => Number(item.amount)),
        itemStyle: { color: '#409eff' },
        lineStyle: { width: 2 },
        areaStyle: { opacity: 0.15 },
      },
    ],
  }
}

function buildStatusOption(distribution: OrderStatusDistributionVO[]): echarts.EChartsOption {
  return {
    tooltip: { trigger: 'item', formatter: '{b}: {c} 单（{d}%）' },
    legend: { bottom: 0, type: 'scroll' },
    series: [
      {
        name: '订单状态',
        type: 'pie',
        radius: ['40%', '65%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: true,
        itemStyle: { borderRadius: 4, borderColor: '#fff', borderWidth: 2 },
        label: { formatter: '{b}\n{c}' },
        data: distribution.map((item) => ({
          name: item.statusName,
          value: Number(item.count),
        })),
      },
    ],
  }
}

function buildStockOption(top10: StockVO[]): echarts.EChartsOption {
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 8, right: 24, top: 16, bottom: 8, containLabel: true },
    xAxis: { type: 'value', name: '可用库存' },
    yAxis: {
      type: 'category',
      inverse: true,
      data: top10.map((item) => `${item.skuCode} ${item.skuName}`),
      axisLabel: { width: 120, overflow: 'truncate' },
    },
    series: [
      {
        name: '可用库存',
        type: 'bar',
        data: top10.map((item) => Number(item.availableQty)),
        barMaxWidth: 16,
        itemStyle: { color: '#f56c6c', borderRadius: [0, 4, 4, 0] },
      },
    ],
  }
}

function buildGaugeOption(rate: number): echarts.EChartsOption {
  return {
    series: [
      {
        type: 'gauge',
        startAngle: 210,
        endAngle: -30,
        min: 0,
        max: 100,
        radius: '90%',
        progress: { show: true, width: 14, itemStyle: { color: '#67c23a' } },
        axisLine: { lineStyle: { width: 14, color: [[1, '#ebeef5']] } },
        axisTick: { show: false },
        splitLine: { show: false },
        axisLabel: { show: false },
        pointer: { show: false },
        anchor: { show: false },
        title: { offsetCenter: [0, '35%'], fontSize: 14, color: '#909399' },
        detail: {
          valueAnimation: true,
          formatter: '{value}%',
          offsetCenter: [0, '0%'],
          fontSize: 28,
          fontWeight: 600,
          color: '#303133',
        },
        data: [{ value: Number(rate), name: 'Agent 任务完成率' }],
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
  if (gaugeChartRef.value) {
    gaugeChart = echarts.init(gaugeChartRef.value)
    instances.push(gaugeChart)
  }
  chartsReady = true
}

function renderCharts() {
  const data = stats.value
  if (!data) {
    return
  }
  ensureCharts()
  salesChart?.setOption(buildSalesOption(data.salesTrend), true)
  statusChart?.setOption(buildStatusOption(data.orderStatusDistribution), true)
  stockChart?.setOption(buildStockOption(data.lowStockTop10), true)
  gaugeChart?.setOption(buildGaugeOption(data.agentTaskCompletionRate), true)
}

async function loadStats() {
  loading.value = true
  try {
    stats.value = await getDashboardStats()
    await nextTick()
    renderCharts()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载工作台统计失败')
  } finally {
    loading.value = false
  }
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
  ;[salesChartRef, statusChartRef, stockChartRef, gaugeChartRef].forEach((target) => {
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
  gaugeChart = null
})
</script>

<template>
  <div v-loading="loading" class="workbench">
    <div class="workbench-toolbar">
      <span class="workbench-tip">数据来自实时统计接口</span>
      <el-button size="small" :loading="loading" @click="loadStats">刷新</el-button>
    </div>

    <div class="workbench-grid">
      <el-card shadow="never" class="chart-card">
        <template #header>
          <span class="chart-title">销售额趋势（近 7 日）</span>
        </template>
        <div ref="salesChartRef" class="chart" />
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <span class="chart-title">订单状态分布</span>
        </template>
        <div ref="statusChartRef" class="chart" />
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <span class="chart-title">库存预警 TOP10</span>
        </template>
        <div ref="stockChartRef" class="chart" />
      </el-card>

      <el-card shadow="never" class="chart-card">
        <template #header>
          <span class="chart-title">Agent 任务完成率</span>
        </template>
        <div ref="gaugeChartRef" class="chart" />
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
  margin-bottom: 12px;
}

.workbench-tip {
  font-size: 13px;
  color: #909399;
}

.workbench-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.chart-card {
  min-width: 0;
  overflow: hidden;
}

.chart-card :deep(.el-card__body) {
  padding: 12px;
}

.chart-title {
  display: block;
  font-size: 15px;
  font-weight: 600;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chart {
  width: 100%;
  height: 320px;
}

/* 窄屏单列，避免 375px 下出现横向溢出 */
@media (max-width: 900px) {
  .workbench-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .chart {
    height: 280px;
  }
}
</style>
