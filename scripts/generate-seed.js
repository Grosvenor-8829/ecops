/**
 * ECops 种子数据生成器（离线、一次性、确定性）
 * 生成：
 *   backend/src/main/resources/db/migration/V2.1__seed_base_data.sql
 *   backend/src/main/resources/db/migration/V2.2__seed_anomaly_data.sql
 *   backend/src/main/resources/db/migration/V2.3__seed_orders.sql
 * 不参与运行时，仅用于静态生成 SQL 后提交。
 */
const fs = require('fs')
const path = require('path')

const outDir = path.resolve(__dirname, '../backend/src/main/resources/db/migration')

const esc = (s) => String(s).replace(/'/g, "''")
const q = (s) => `'${esc(s)}'`
const money = (v) => Number(v).toFixed(2)

function mulberry32(a) {
  return function () {
    a |= 0
    a = (a + 0x6d2b79f5) | 0
    let t = Math.imul(a ^ (a >>> 15), 1 | a)
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}

const agoMin = (m) => `DATE_SUB(NOW(), INTERVAL ${m} MINUTE)`

// =====================================================================
// 基础数据：分类 / SPU / SKU / 库存 / 优惠券模板 / agent_def
// =====================================================================
const categoryNames = [
  '数码影音', '手机配件', '电脑办公', '家用电器', '厨卫用品',
  '服饰鞋包', '美妆个护', '食品饮料', '运动户外', '母婴玩具',
]

const productNames = [
  ['无线蓝牙耳机', '头戴式降噪耳机', '蓝牙音箱', '智能手表', '便携投影仪', '运动相机', '智能手环', '数码收纳包'],
  ['快充充电宝', '磁吸手机壳', '高清钢化膜', '无线充电器', '车载手机支架', 'Type-C 数据线', '手机散热背夹', '自拍杆'],
  ['机械键盘', '无线鼠标', '显示器支架', 'USB-C 扩展坞', '笔记本电脑包', '移动固态硬盘', '桌面台灯', '便携打印机'],
  ['空气净化器', '电热水壶', '加湿器', '扫地机器人', '电风扇', '挂烫机', '净水器', '微波炉'],
  ['保温杯', '不粘炒锅', '餐具套装', '厨房收纳架', '置物沥水架', '洗菜沥水篮', '毛巾置物架', '洗衣液套装'],
  ['纯棉T恤', '休闲连帽卫衣', '轻便运动鞋', '双肩背包', '直筒牛仔裤', '针织开衫', '棒球帽', '帆布托特包'],
  ['保湿面霜', '氨基酸洁面', '滋润护手霜', '变色唇膏', '修护洗发水', '清爽沐浴露', '电动牙刷', '亲肤化妆棉'],
  ['每日坚果礼盒', '挂耳咖啡', '高山绿茶', '苏打饼干', '混合果干', '纯牛奶整箱', '天然蜂蜜', '风味速食面'],
  ['防滑瑜伽垫', '计数跳绳', '运动水壶', '登山背包', '速干毛巾', '运动护膝', '户外露营灯', '泡沫轴'],
  ['益智积木', '儿童绘本', '婴儿湿巾', '毛绒玩偶', '儿童吸管杯', '进阶拼图', '轻便婴儿车', '软底学步鞋'],
]

const categories = categoryNames.map((name, i) => ({
  id: i + 1,
  parent_id: 0,
  name,
  sort: i + 1,
  status: 1,
}))

const spus = []
let spuId = 0
for (let c = 0; c < 10; c++) {
  const count = c < 5 ? 8 : 7 // 5*8 + 5*7 = 75
  for (let k = 0; k < count; k++) {
    spuId += 1
    const name = productNames[c][k]
    spus.push({
      id: spuId,
      category_id: c + 1,
      spu_name: name,
      subtitle: `${name} 品质优选`,
      description: `演示商品：${name}，用于 ECops 演示与联调。`,
      status: spuId % 9 === 0 ? 0 : 1,
      cover_placeholder: `cover-${(spuId % 8) + 1}`,
    })
  }
}

const skus = []
for (let idx = 0; idx < 150; idx++) {
  const id = 1001 + idx
  const spu = spus[idx % 75]
  const spec = idx % 2 === 0 ? '标准版' : '尊享版'
  const isDemoPrice = id === 1001 || (id >= 1141 && id <= 1148)
  const price = isDemoPrice ? 99.0 : Number((29 + ((idx * 13) % 45) * 5 + 0.9).toFixed(2))
  const isOffShelf = idx % 11 === 0 && id !== 1001 && !(id >= 1141 && id <= 1148)
  skus.push({
    id,
    spu_id: spu.id,
    sku_code: `SKU${id}`,
    sku_name: `${spu.spu_name} ${spec}`,
    spec_name: spec,
    price: money(price),
    status: isOffShelf ? 0 : 1,
  })
}
const skuById = new Map(skus.map((s) => [s.id, s]))

// 库存：1001~1010 低库存（<10，用于库存预警 TOP10）
const lowStock = { 1001: 3, 1002: 5, 1003: 6, 1004: 8, 1005: 9, 1006: 4, 1007: 7, 1008: 2, 1009: 5, 1010: 6 }
// 演示订单涉及的 SKU：最终库存已反映种子流水
const demoStock = {
  1141: { available_qty: 49, locked_qty: 1, version: 1 },
  1142: { available_qty: 58, locked_qty: 2, version: 1 },
  1143: { available_qty: 79, locked_qty: 0, version: 2 },
  1144: { available_qty: 68, locked_qty: 0, version: 2 },
  1145: { available_qty: 89, locked_qty: 0, version: 2 },
  1146: { available_qty: 39, locked_qty: 0, version: 2 },
  1147: { available_qty: 99, locked_qty: 0, version: 2 },
  1148: { available_qty: 108, locked_qty: 0, version: 2 },
}
const stocks = []
for (let idx = 0; idx < 150; idx++) {
  const id = 1001 + idx
  if (demoStock[id]) {
    stocks.push({ sku_id: id, ...demoStock[id] })
  } else if (lowStock[id] !== undefined) {
    stocks.push({ sku_id: id, available_qty: lowStock[id], locked_qty: 0, version: 0 })
  } else {
    stocks.push({ sku_id: id, available_qty: 30 + ((idx * 17) % 120), locked_qty: 0, version: 0 })
  }
}

const couponTemplates = [
  { id: 1, name: '满100减10', amount: '10.00', threshold: '100.00', total_qty: 1000, issued_qty: 0, status: 1 },
  { id: 2, name: '满200减30', amount: '30.00', threshold: '200.00', total_qty: 500, issued_qty: 0, status: 1 },
  { id: 3, name: '无门槛5元券', amount: '5.00', threshold: '0.00', total_qty: 2000, issued_qty: 0, status: 1 },
  { id: 4, name: '满300减50', amount: '50.00', threshold: '300.00', total_qty: 300, issued_qty: 0, status: 1 },
]

const agentDefs = [
  { id: 1, agent_code: 'ORDER', agent_name: 'OrderAgent', agent_type: 'EXECUTOR', description: '订单执行 Agent：查询订单状态/明细/收货信息，输出取消订单、修改地址建议' },
  { id: 2, agent_code: 'INVENTORY', agent_name: 'InventoryAgent', agent_type: 'EXECUTOR', description: '库存执行 Agent：查询可用库存/流水/低库存，输出锁定、调拨、补货建议' },
  { id: 3, agent_code: 'LOGISTICS', agent_name: 'LogisticsAgent', agent_type: 'EXECUTOR', description: '物流执行 Agent：查询物流轨迹/时效，输出补发、拦截建议' },
  { id: 4, agent_code: 'RISK', agent_name: 'RiskAgent', agent_type: 'EXECUTOR', description: '支付/风控执行 Agent：查询支付/退款/风控规则，输出退款、阻断建议' },
  { id: 5, agent_code: 'SERVICE', agent_name: 'ServiceAgent', agent_type: 'EXECUTOR', description: '客服执行 Agent：查询异常/补偿规则/优惠券模板，输出发券、安抚回复建议' },
  { id: 6, agent_code: 'PRODUCT_OPS', agent_name: 'ProductOpsAgent', agent_type: 'EXECUTOR', description: '商品运营执行 Agent：查询 SPU/SKU/分类/销量/库存/优惠券模板，只输出运营建议与文案草稿，不写库' },
  { id: 7, agent_code: 'PLANNER', agent_name: 'Planner', agent_type: 'ORCHESTRATOR', description: '规划器：按异常类型/运营诊断选择需要调用的执行 Agent 列表' },
  { id: 8, agent_code: 'REVIEWER', agent_name: 'Reviewer', agent_type: 'ORCHESTRATOR', description: '仲裁器：按纯 Java 规则仲裁冲突并选出最终方案，LLM 仅生成解释文案' },
]

// 8 笔固定演示订单，覆盖 E1~E5（V2.2 异常全部引用这些订单号）
const demoOrders = [
  {
    id: 1, order_no: 'EC-DEMO-E1-001', type: 'E1', status: 20, total: '99.00',
    createdMin: 185, paidMin: 120,
    receiver: ['张三', '13800138000', '上海市浦东新区演示路 1 号'],
    items: [{ sku_id: 1141, quantity: 1, price: '99.00' }],
    payment: { pay_no: 'PAY-DEMO-E1-001', status: 'SUCCESS', amount: '99.00' },
    flows: [
      { sku_id: 1141, biz_type: 'LOCK', change_qty: 1, before_qty: 50, after_qty: 49, atMin: 120 },
    ],
  },
  {
    id: 2, order_no: 'EC-DEMO-E1-002', type: 'E1', status: 20, total: '198.00',
    createdMin: 245, paidMin: 180,
    receiver: ['王五', '13900139000', '北京市朝阳区演示路 2 号'],
    items: [{ sku_id: 1142, quantity: 2, price: '99.00' }],
    payment: { pay_no: 'PAY-DEMO-E1-002', status: 'SUCCESS', amount: '198.00' },
    flows: [
      { sku_id: 1142, biz_type: 'LOCK', change_qty: 2, before_qty: 60, after_qty: 58, atMin: 180 },
    ],
  },
  {
    id: 3, order_no: 'EC-DEMO-E2-001', type: 'E2', status: 20, total: '99.00',
    createdMin: 4385, paidMin: 4380, // 3 天前支付，超过 48h
    receiver: ['赵六', '13700137000', '广州市天河区演示路 3 号'],
    items: [{ sku_id: 1143, quantity: 1, price: '99.00' }],
    payment: { pay_no: 'PAY-DEMO-E2-001', status: 'SUCCESS', amount: '99.00' },
    flows: [
      { sku_id: 1143, biz_type: 'LOCK', change_qty: 1, before_qty: 80, after_qty: 79, atMin: 4380 },
      { sku_id: 1143, biz_type: 'DEDUCT', change_qty: 1, before_qty: 79, after_qty: 79, atMin: 4380 },
    ],
  },
  {
    id: 4, order_no: 'EC-DEMO-E2-002', type: 'E2', status: 20, total: '198.00',
    createdMin: 5765, paidMin: 5760, // 4 天前支付
    receiver: ['孙七', '13600136000', '深圳市南山区演示路 4 号'],
    items: [{ sku_id: 1144, quantity: 2, price: '99.00' }],
    payment: { pay_no: 'PAY-DEMO-E2-002', status: 'SUCCESS', amount: '198.00' },
    flows: [
      { sku_id: 1144, biz_type: 'LOCK', change_qty: 2, before_qty: 70, after_qty: 68, atMin: 5760 },
      { sku_id: 1144, biz_type: 'DEDUCT', change_qty: 2, before_qty: 68, after_qty: 68, atMin: 5760 },
    ],
  },
  {
    id: 5, order_no: 'EC-DEMO-E3-001', type: 'E3', status: 30, total: '99.00',
    createdMin: 86405, paidMin: 86400, // 6 天前
    receiver: ['周八', '13500135000', '杭州市西湖区演示路 5 号'],
    items: [{ sku_id: 1145, quantity: 1, price: '99.00' }],
    payment: { pay_no: 'PAY-DEMO-E3-001', status: 'SUCCESS', amount: '99.00' },
    flows: [
      { sku_id: 1145, biz_type: 'LOCK', change_qty: 1, before_qty: 90, after_qty: 89, atMin: 86400 },
      { sku_id: 1145, biz_type: 'DEDUCT', change_qty: 1, before_qty: 89, after_qty: 89, atMin: 86400 },
    ],
    logistics: { status: '运输中', atMin: 5760 }, // 4 天前，超过 72h
  },
  {
    id: 6, order_no: 'EC-DEMO-E4-001', type: 'E4', status: 30, total: '99.00',
    createdMin: 2885, paidMin: 2880, // 2 天前
    receiver: ['吴九', '12345', '成都市武侯区演示路 6 号'], // 手机号非法
    items: [{ sku_id: 1146, quantity: 1, price: '99.00' }],
    payment: { pay_no: 'PAY-DEMO-E4-001', status: 'SUCCESS', amount: '99.00' },
    flows: [
      { sku_id: 1146, biz_type: 'LOCK', change_qty: 1, before_qty: 40, after_qty: 39, atMin: 2880 },
      { sku_id: 1146, biz_type: 'DEDUCT', change_qty: 1, before_qty: 39, after_qty: 39, atMin: 2880 },
    ],
    logistics: { status: '运输中', atMin: 120 }, // 2 小时前，避免 E3
  },
  {
    id: 7, order_no: 'EC-DEMO-E5-001', type: 'E5', status: 40, total: '99.00',
    createdMin: 14405, paidMin: 14400, // 10 天前
    receiver: ['郑十', '13400134000', '南京市鼓楼区演示路 7 号'],
    items: [{ sku_id: 1147, quantity: 1, price: '99.00' }],
    payment: { pay_no: 'PAY-DEMO-E5-001', status: 'SUCCESS', amount: '99.00' },
    flows: [
      { sku_id: 1147, biz_type: 'LOCK', change_qty: 1, before_qty: 100, after_qty: 99, atMin: 14400 },
      { sku_id: 1147, biz_type: 'DEDUCT', change_qty: 1, before_qty: 99, after_qty: 99, atMin: 14400 },
    ],
    refund: { refund_no: 'REF-DEMO-E5-001', status: 'SUCCESS', amount: '99.00', atMin: 120 }, // 2 小时前，无 RELEASE 流水
  },
  {
    id: 8, order_no: 'EC-DEMO-E5-002', type: 'E5', status: 40, total: '198.00',
    createdMin: 17285, paidMin: 17280, // 12 天前
    receiver: ['钱十一', '13300133000', '武汉市洪山区演示路 8 号'],
    items: [{ sku_id: 1148, quantity: 2, price: '99.00' }],
    payment: { pay_no: 'PAY-DEMO-E5-002', status: 'SUCCESS', amount: '198.00' },
    flows: [
      { sku_id: 1148, biz_type: 'LOCK', change_qty: 2, before_qty: 110, after_qty: 108, atMin: 17280 },
      { sku_id: 1148, biz_type: 'DEDUCT', change_qty: 2, before_qty: 108, after_qty: 108, atMin: 17280 },
    ],
    refund: { refund_no: 'REF-DEMO-E5-002', status: 'SUCCESS', amount: '198.00', atMin: 1440 }, // 1 天前
  },
]

// =====================================================================
// V2.1__seed_base_data.sql
// =====================================================================
const lines = []
lines.push('-- =====================================================================')
lines.push('-- ECops 切片6/2：基础演示种子数据')
lines.push('-- V2.1__seed_base_data.sql')
lines.push('--')
lines.push('-- 说明：')
lines.push('--   1. 结构与数据分离：本脚本只放种子数据，DDL 在 V1 / V2。')
lines.push('--   2. 内容：分类 10、SPU 75、SKU 150、库存、优惠券模板 4、')
lines.push('--      agent_def（6 执行 + 2 编排）、8 笔固定演示订单及其明细/支付/流水/物流/退款。')
lines.push('--   3. 演示订单固定 order_no 供 V2.2__seed_anomaly_data.sql 引用，')
lines.push('--      数据与 AnomalyDetector 的 E1~E5 判定条件自洽且互不误报。')
lines.push('--   4. 由 scripts/generate-seed.js 确定性生成后静态提交，不在运行时随机生成。')
lines.push('-- =====================================================================')
lines.push('')
lines.push('-- ---------------------------------------------------------------------')
lines.push('-- 分类 10 条')
lines.push('-- ---------------------------------------------------------------------')
lines.push('INSERT INTO category (id, parent_id, name, sort, status) VALUES')
for (let i = 0; i < categories.length; i++) {
  const c = categories[i]
  lines.push(`(${c.id}, ${c.parent_id}, ${q(c.name)}, ${c.sort}, ${c.status})${i < categories.length - 1 ? ',' : ';'}`)
}
lines.push('')
lines.push('-- ---------------------------------------------------------------------')
lines.push('-- SPU 75 条')
lines.push('-- ---------------------------------------------------------------------')
lines.push('INSERT INTO spu (id, category_id, spu_name, subtitle, description, status, cover_placeholder) VALUES')
for (let i = 0; i < spus.length; i++) {
  const s = spus[i]
  lines.push(`(${s.id}, ${s.category_id}, ${q(s.spu_name)}, ${q(s.subtitle)}, ${q(s.description)}, ${s.status}, ${q(s.cover_placeholder)})${i < spus.length - 1 ? ',' : ';'}`)
}
lines.push('')
lines.push('-- ---------------------------------------------------------------------')
lines.push('-- SKU 150 条（id 1001~1150，演示 SKU 1001）')
lines.push('-- ---------------------------------------------------------------------')
lines.push('INSERT INTO sku (id, spu_id, sku_code, sku_name, spec_name, price, status) VALUES')
for (let i = 0; i < skus.length; i++) {
  const s = skus[i]
  lines.push(`(${s.id}, ${s.spu_id}, ${q(s.sku_code)}, ${q(s.sku_name)}, ${q(s.spec_name)}, ${s.price}, ${s.status})${i < skus.length - 1 ? ',' : ';'}`)
}
lines.push('')
lines.push('-- ---------------------------------------------------------------------')
lines.push('-- 库存（每个 SKU 一条；1001~1010 低库存 <10；1141~1148 已反映演示订单流水）')
lines.push('-- ---------------------------------------------------------------------')
lines.push('INSERT INTO stock (sku_id, available_qty, locked_qty, version) VALUES')
for (let i = 0; i < stocks.length; i++) {
  const s = stocks[i]
  lines.push(`(${s.sku_id}, ${s.available_qty}, ${s.locked_qty}, ${s.version})${i < stocks.length - 1 ? ',' : ';'}`)
}
lines.push('')
lines.push('-- ---------------------------------------------------------------------')
lines.push('-- 优惠券模板 4 条')
lines.push('-- ---------------------------------------------------------------------')
lines.push('INSERT INTO coupon_template (id, name, amount, threshold, total_qty, issued_qty, status) VALUES')
couponTemplates.forEach((c, i) => {
  lines.push(`(${c.id}, ${q(c.name)}, ${c.amount}, ${c.threshold}, ${c.total_qty}, ${c.issued_qty}, ${c.status})${i < couponTemplates.length - 1 ? ',' : ';'}`)
})
lines.push('')
lines.push('-- ---------------------------------------------------------------------')
lines.push('-- agent_def：6 执行 Agent + 2 编排角色')
lines.push('-- ---------------------------------------------------------------------')
lines.push('INSERT INTO agent_def (id, agent_code, agent_name, agent_type, description) VALUES')
agentDefs.forEach((a, i) => {
  lines.push(`(${a.id}, ${q(a.agent_code)}, ${q(a.agent_name)}, ${q(a.agent_type)}, ${q(a.description)})${i < agentDefs.length - 1 ? ',' : ';'}`)
})
lines.push('')
lines.push('-- ---------------------------------------------------------------------')
lines.push('-- 固定演示订单 8 笔（覆盖 E1~E5；后续产生的动态时间条件以 NOW() 为基准）')
lines.push('-- ---------------------------------------------------------------------')
lines.push('INSERT INTO `order` (id, order_no, user_id, total_amount, status, paid_at, receiver_name, receiver_phone, receiver_address, created_at) VALUES')
demoOrders.forEach((o, i) => {
  lines.push(`(${o.id}, ${q(o.order_no)}, 1, ${o.total}, ${o.status}, ${agoMin(o.paidMin)}, ${q(o.receiver[0])}, ${q(o.receiver[1])}, ${q(o.receiver[2])}, ${agoMin(o.createdMin)})${i < demoOrders.length - 1 ? ',' : ';'}`)
})
lines.push('')
lines.push('INSERT INTO order_item (order_id, sku_id, quantity, price, total_price) VALUES')
const itemRows = []
for (const o of demoOrders) {
  for (const it of o.items) {
    itemRows.push(`(${o.id}, ${it.sku_id}, ${it.quantity}, ${it.price}, ${money(Number(it.price) * it.quantity)})`)
  }
}
lines.push(itemRows.join(',\n') + ';')
lines.push('')
lines.push('INSERT INTO payment_record (order_no, pay_no, status, amount, created_at) VALUES')
lines.push(demoOrders.map((o) => `(${q(o.order_no)}, ${q(o.payment.pay_no)}, ${q(o.payment.status)}, ${o.payment.amount}, ${agoMin(o.paidMin)})`).join(',\n') + ';')
lines.push('')
lines.push('INSERT INTO stock_flow (sku_id, order_no, biz_type, change_qty, before_qty, after_qty, created_at) VALUES')
const flowRows = []
for (const o of demoOrders) {
  for (const f of o.flows) {
    flowRows.push(`(${f.sku_id}, ${q(o.order_no)}, ${q(f.biz_type)}, ${f.change_qty}, ${f.before_qty}, ${f.after_qty}, ${agoMin(f.atMin)})`)
  }
}
lines.push(flowRows.join(',\n') + ';')
lines.push('')
const logiOrders = demoOrders.filter((o) => o.logistics)
lines.push('INSERT INTO logistics_track (order_no, status, last_track_at) VALUES')
lines.push(logiOrders.map((o) => `(${q(o.order_no)}, ${q(o.logistics.status)}, ${agoMin(o.logistics.atMin)})`).join(',\n') + ';')
lines.push('')
const refundOrders = demoOrders.filter((o) => o.refund)
lines.push('INSERT INTO refund_record (order_no, refund_no, status, amount, created_at) VALUES')
lines.push(refundOrders.map((o) => `(${q(o.order_no)}, ${q(o.refund.refund_no)}, ${q(o.refund.status)}, ${o.refund.amount}, ${agoMin(o.refund.atMin)})`).join(',\n') + ';')
lines.push('')

fs.writeFileSync(path.join(outDir, 'V2.1__seed_base_data.sql'), lines.join('\n'), 'utf8')

// =====================================================================
// V2.2__seed_anomaly_data.sql
// =====================================================================
const anomalyLines = []
anomalyLines.push('-- =====================================================================')
anomalyLines.push('-- ECops 切片6/2：演示异常种子数据')
anomalyLines.push('-- V2.2__seed_anomaly_data.sql')
anomalyLines.push('--')
anomalyLines.push('-- 说明：')
anomalyLines.push('--   1. 全部引用 V2.1__seed_base_data.sql 中的固定演示订单号，共 8 条；')
anomalyLines.push('--      覆盖 E1~E5（E1/E2/E5 各 2 条，E3/E4 各 1 条），状态均为 0 未处理。')
anomalyLines.push('--   2. 与 AnomalyDetector 判定条件自洽，不引用 V2.3 批量订单。')
anomalyLines.push('--   3. 由 scripts/generate-seed.js 确定性生成后静态提交。')
anomalyLines.push('-- =====================================================================')
anomalyLines.push('')
anomalyLines.push('INSERT INTO order_anomaly (order_no, anomaly_type, status, detect_time) VALUES')
demoOrders.forEach((o, i) => {
  anomalyLines.push(`(${q(o.order_no)}, ${q(o.type)}, 0, NOW())${i < demoOrders.length - 1 ? ',' : ';'}`)
})
anomalyLines.push('')

fs.writeFileSync(path.join(outDir, 'V2.2__seed_anomaly_data.sql'), anomalyLines.join('\n'), 'utf8')

// =====================================================================
// V2.3__seed_orders.sql（200~250 笔订单 + 明细，不写 stock/stock_flow 等）
// =====================================================================
const TOTAL_BATCH_ORDERS = 240
const statusDistribution = []
for (let i = 0; i < 20; i++) statusDistribution.push(10)
for (let i = 0; i < 30; i++) statusDistribution.push(20)
for (let i = 0; i < 40; i++) statusDistribution.push(30)
for (let i = 0; i < 90; i++) statusDistribution.push(40)
for (let i = 0; i < 40; i++) statusDistribution.push(50)
for (let i = 0; i < 20; i++) statusDistribution.push(60) // 20+30+40+90+40+20=240

// 固定种子打乱状态分布
const rndShuffle = mulberry32(20261214)
for (let i = statusDistribution.length - 1; i > 0; i--) {
  const j = Math.floor(rndShuffle() * (i + 1))
  ;[statusDistribution[i], statusDistribution[j]] = [statusDistribution[j], statusDistribution[i]]
}

const surnames = ['张', '王', '李', '赵', '刘', '陈', '杨', '黄', '周', '吴']
const rnd = mulberry32(20261215)
const batchOrders = []
const batchItems = []
for (let i = 0; i < TOTAL_BATCH_ORDERS; i++) {
  const id = 101 + i
  const status = statusDistribution[i]
  const receiverName = `${surnames[i % surnames.length]}先生`
  const receiverPhone = `139${String(10000000 + i).padStart(8, '0')}`
  const receiverAddress = `北京市朝阳区示范路 ${i + 1} 号`
  let createdMin
  let paidMin = null
  if (status === 20) {
    // 近 24 小时内，paid_at 必在 48h 内，避免 E2
    const mins = 30 + ((i * 37) % 1080)
    createdMin = mins + 5
    paidMin = mins
  } else if (status === 30 || status === 40) {
    createdMin = 120 + ((i * 431) % (180 * 24 * 60))
    paidMin = createdMin - 10
  } else {
    createdMin = 60 + ((i * 557) % (180 * 24 * 60))
    paidMin = null
  }

  const itemCount = 1 + Math.floor(rnd() * 3) // 1~3 个明细
  let total = 0
  for (let k = 0; k < itemCount; k++) {
    const skuId = 1001 + Math.floor(rnd() * 150)
    const sku = skuById.get(skuId)
    const quantity = 1 + Math.floor(rnd() * 3)
    const price = Number(sku.price)
    const totalPrice = Number(money(price * quantity))
    total += totalPrice
    batchItems.push({ order_id: id, sku_id: skuId, quantity, price, total_price: totalPrice.toFixed(2) })
  }
  batchOrders.push({
    id,
    order_no: `EC-SEED-${String(id).padStart(6, '0')}`,
    user_id: 1 + (i % 5),
    total_amount: money(total),
    status,
    paid_at: paidMin === null ? 'NULL' : agoMin(paidMin),
    receiver_name: receiverName,
    receiver_phone: receiverPhone,
    receiver_address: receiverAddress,
    created_at: agoMin(createdMin),
  })
}

const batchLines = []
batchLines.push('-- =====================================================================')
batchLines.push('-- ECops 切片6/2：批量历史订单种子数据')
batchLines.push('-- V2.3__seed_orders.sql')
batchLines.push('--')
batchLines.push('-- 说明：')
batchLines.push('--   1. 仅写 `order` 与 `order_item`，不批量写 stock / stock_flow / payment /')
batchLines.push('--      refund / logistics_track，避免与 V2.1 库存种子冲突。')
batchLines.push('--   2. 共 240 笔，近 6 个月，状态分布：10×20、20×30、30×40、40×90、50×40、60×20。')
batchLines.push('--   3. 防误报约束：')
batchLines.push('--      - 无 payment_record / refund_record / logistics_track，不会触发 E1/E3/E5；')
batchLines.push('--      - 状态 20 的 paid_at 均在 24 小时内，不会触发 E2；')
batchLines.push('--      - 收货手机号均为合法 11 位、地址非空，不会触发 E4。')
batchLines.push('--   4. 由 scripts/generate-seed.js 确定性生成后静态提交。')
batchLines.push('-- =====================================================================')
batchLines.push('')
batchLines.push('INSERT INTO `order` (id, order_no, user_id, total_amount, status, paid_at, receiver_name, receiver_phone, receiver_address, created_at) VALUES')
batchOrders.forEach((o, i) => {
  batchLines.push(`(${o.id}, ${q(o.order_no)}, ${o.user_id}, ${o.total_amount}, ${o.status}, ${o.paid_at}, ${q(o.receiver_name)}, ${q(o.receiver_phone)}, ${q(o.receiver_address)}, ${o.created_at})${i < batchOrders.length - 1 ? ',' : ';'}`)
})
batchLines.push('')
batchLines.push('INSERT INTO order_item (order_id, sku_id, quantity, price, total_price) VALUES')
for (let i = 0; i < batchItems.length; i++) {
  const it = batchItems[i]
  batchLines.push(`(${it.order_id}, ${it.sku_id}, ${it.quantity}, ${it.price.toFixed(2)}, ${it.total_price})${i < batchItems.length - 1 ? ',' : ';'}`)
}
batchLines.push('')

fs.writeFileSync(path.join(outDir, 'V2.3__seed_orders.sql'), batchLines.join('\n'), 'utf8')

console.log('seed SQL generated:', {
  categories: categories.length,
  spus: spus.length,
  skus: skus.length,
  stocks: stocks.length,
  couponTemplates: couponTemplates.length,
  agentDefs: agentDefs.length,
  demoOrders: demoOrders.length,
  anomalies: demoOrders.length,
  batchOrders: batchOrders.length,
  batchItems: batchItems.length,
})
