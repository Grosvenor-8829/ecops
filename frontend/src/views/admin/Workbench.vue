<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'

// TODO: 替换为真实 API
const salesTrendData = {
  dates: ['12-08', '12-09', '12-10', '12-11', '12-12', '12-13', '12-14'],
  amounts: [12800, 15600, 14200, 18900, 23600, 20400, 25700],
}

// TODO: 替换为真实 API
const orderStatusData = [
  { name: '待支付', value: 12 },
  { name: '已支付待发货', value: 28 },
  { name: '已发货', value: 45 },
  { name: '已完成', value: 120 },
  { name: '已取消', value: 8 },
  { name: '异常', value: 6 },
]

// TODO: 替换为真实 API
const stockWarningData = {
  names: [
    'SKU1001 演示商品',
    'SKU1002 无线蓝牙耳机',
    'SKU1003 机械键盘',
    'SKU1004 显示器支架',
    'SKU1005 便携充电宝',
    'SKU1006 USB-C 扩展坞',
    'SKU1007 智能手环',
    'SKU1008 桌面台灯',
    'SKU1009 降噪耳机',
    'SKU1010 蓝牙音箱',
  ],
  quantities: [3, 5, 6, 8, 9, 11, 12, 14, 15, 17],
}

// TODO: 替换为真实 API
const agentCompletionRate = 86.5

const salesChartRef = ref<HTMLDivElement | null>(null)
const statusChartRef = ref<HTMLDivElement | null>(null)
const stockChartRef = ref<HTMLDivElement | null>(null)
const gaugeChartRef = ref<HTMLDivElement | null>(null)

const instances: echarts.ECharts[] = []
let observer: ResizeObserver | null = null
let resizeFrame = 0

function buildSalesOption(): echarts.EChartsOption {
  return {
    tooltip: {
      trigger: 'axis',
      valueFormatter: (value) => `¥${String(value)}`,
    },
    grid: { left: 8, right: 16, top: 24, bottom: 8, containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: salesTrendData.dates,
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
        data: salesTrendData.amounts,
        itemStyle: { color: '#409eff' },
        lineStyle: { width: 2 },
        areaStyle: { opacity: 0.15 },
      },
    ],
  }
}

function buildStatusOption(): echarts.EChartsOption {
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
        data: orderStatusData,
      },
    ],
  }
}

function buildStockOption(): echarts.EChartsOption {
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 8, right: 24, top: 16, bottom: 8, containLabel: true },
    xAxis: { type: 'value', name: '可用库存' },
    yAxis: {
      type: 'category',
      inverse: true,
      data: stockWarningData.names,
      axisLabel: { width: 96, overflow: 'truncate' },
    },
    series: [
      {
        name: '可用库存',
        type: 'bar',
        data: stockWarningData.quantities,
        barMaxWidth: 16,
        itemStyle: { color: '#f56c6c', borderRadius: [0, 4, 4, 0] },
      },
    ],
  }
}

function buildGaugeOption(): echarts.EChartsOption {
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
        data: [{ value: agentCompletionRate, name: 'Agent 任务完成率' }],
      },
    ],
  }
}

function mountChart(element: HTMLDivElement | null, option: echarts.EChartsOption) {
  if (!element) {
    return
  }
  const chart = echarts.init(element)
  chart.setOption(option)
  instances.push(chart)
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
  mountChart(salesChartRef.value, buildSalesOption())
  mountChart(statusChartRef.value, buildStatusOption())
  mountChart(stockChartRef.value, buildStockOption())
  mountChart(gaugeChartRef.value, buildGaugeOption())

  // 每个图表都监听窗口与容器尺寸变化
  window.addEventListener('resize', handleResize)
  observer = new ResizeObserver(handleResize)
  ;[salesChartRef, statusChartRef, stockChartRef, gaugeChartRef].forEach((target) => {
    if (target.value) {
      observer?.observe(target.value)
    }
  })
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
})
</script>

<template>
  <div class="workbench">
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
