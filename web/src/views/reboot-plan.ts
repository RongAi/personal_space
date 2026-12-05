// @ts-nocheck
/**
 * 人生重启计划 2026 · 交互逻辑
 *
 * 由原单文件版本移植，保留全部 13 个板块与交互（热力图拖选、六维雷达、
 * 趋势图、复选框、可编辑复盘、月度录入、导入导出、打印等），
 * 唯一变化：持久化由 localStorage 改为 REST API（数据库）。
 */

let ROOT: HTMLElement | null = null
let S: any = null
let OPTS: any = null
let saveTimer: any = null
let persistTimer: any = null
let cleanupEvents: (() => void) | null = null
let cleanupCurrent: (() => void) | null = null
let revision = 0

const AXES = [
  ['活力体能', 'energy'],
  ['心力情绪', 'mind'],
  ['执行力', 'exec'],
  ['自信力', 'conf'],
  ['专业能力', 'skill'],
  ['社会阅历', 'social'],
]
let TARGET: any = { energy: 75, mind: 75, exec: 80, conf: 75, skill: 80, social: 70 }
let BASE: any = { energy: 35, mind: 30, exec: 25, conf: 30, skill: 45, social: 25 }
const DEFAULT_METRICS = { weight: 65, phone: 5.5, books: 0, trips: 0, outputs: 0, sleep: 0 }

function el(id: string): any {
  return ROOT ? ROOT.querySelector('#' + id) : null
}
function cloneState(state: any): any {
  return JSON.parse(JSON.stringify(state))
}
function esc(s: any): string {
  return String(s == null ? '' : s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
}

/** 触发可见的「已保存」提示，并把整体状态防抖写回数据库。 */
function save(): void {
  const f = el('saveflag')
  if (f) {
    f.classList.add('on')
    clearTimeout(saveTimer)
    saveTimer = setTimeout(() => f.classList.remove('on'), 1100)
  }
  clearTimeout(persistTimer)
  const currentRevision = ++revision
  persistTimer = setTimeout(() => {
    if (OPTS && OPTS.persist) {
      const snapshot = cloneState(S)
      Promise.resolve(OPTS.persist(snapshot))
        .then(() => {
          if (currentRevision === revision && OPTS && OPTS.onSaved) OPTS.onSaved(cloneState(snapshot))
        })
        .catch(() => {
          /* 错误提示统一由 axios 拦截器处理 */
        })
    }
  }, 500)
}

function normalizeState(raw: any): any {
  const r = raw || {}
  return {
    ...r,
    startDate: r.startDate || '2026-11-20',
    heat: r.heat || {},
    checks: r.checks || {},
    notes: r.notes || {},
    exam: r.exam || {},
    scores: Object.assign({}, BASE, r.scores || {}),
    metrics: Object.assign({}, DEFAULT_METRICS, r.metrics || {}),
    monthly: r.monthly || {},
  }
}

/* ==================== static content data ==================== */
const START_ITEMS = [
  ['把手机充电器从床头移到客厅', '2 min'],
  ['把一双好走的鞋放到门口', '30 s'],
  ['找一本 ≤200 页、想读的纸质书，放枕头边', '2 min'],
  ['下楼走 5 分钟（不换衣服也算）', '5 min'],
  ['在纸上写「明天 3 件事」', '2 min'],
  ['回到本页，给今天打第 1 个勾', '10 s'],
]
const SAFETY = [
  ['01', '2 分钟起步', '任何任务只允许先做 2 分钟，做完就允许停', '动机不够时，启动整件事必然失败；启动一个物理动作不需要动机', '把「去健身」换成「穿上鞋站到门口」'],
  ['02', '三档弹性', '保底 / 标准 / 加餐，按当天状态选，不按意志力选', '全有或全无的设计，一次达不到就会全盘放弃', '保底档写死为「下楼 5 分钟或读 1 页或打 1 个勾」'],
  ['03', '断签不清零', '考核用累计打勾数，不用连续天数；断 1 天不归零', '连续天数一断就归零，会诱发「干脆重开一局」', '热力图统计的是 84 格里的完成总数'],
  ['04', '每周只改 1 个变量', '周复盘只允许改 1 处，禁止全面重做计划', '反复重做计划会带来「我在推进」的错觉，行动仍为 0', '周日写「下周只改 1 个变量」那一格'],
  ['05', '环境 > 意志', '用物理摆放替你做决定', '意志力是消耗品，环境是免费的', '鞋放门口、书放枕边、手机进门进盒、充电器不进卧室、短视频 App 移出首屏'],
  ['06', '3 天重启协议', '断 3 天 → 不补不罚，只保留 1 件事 ×3 天', '「补回来」是放弃前最常见的最后一步', '照 D+1 → 3 天 → 回标准档流程走'],
  ['07', '记录不评判', '复盘禁形容词，只写事实与触发条件', '自责会进一步消耗本就不足的自信', '把「又废了」改成「加班到 22:00，0 勾」'],
  ['08', '冻结宏大动作', '前 30 天禁止报课 / 办卡 / 买装备 / 立大志', '准备感会替代行动，还花掉电量', '这些全部进优先级矩阵的冻结区'],
  ['09', 'if-then 预案', '6 个高失败场景提前写死决定', '临场做决定最耗电，最容易被手机接管', '直接用每日计划里那张表'],
  ['10', '允许下调，不允许取消', '目标可以改小，条目不能删', '删条目会让系统在第一次受阻时解体', '季检只能下调一档，不能清空'],
]
const EXAM = ['血压', '血脂', '空腹血糖', '肝功能', '尿酸', 'BMI / 体脂率', '静息心率', '腰围']
const TASKS = [
  {
    k: 'g1',
    t: 'M1–M3 通电期',
    c: 's1',
    items: [
      '完成 6 个「今天就能做」的 2 分钟动作',
      '连续 4 周无「整周 0 勾」',
      '午休快走形成默认动作（≥3 次/周）',
      '手机进门进盒，执行满 4 周',
      '读完第 1 本薄书',
      '完成 4 次周复盘',
    ],
  },
  {
    k: 'g2',
    t: 'M4–M6 加载期',
    c: 's2',
    items: [
      '连续快走/慢跑 30 分钟不喘',
      '居家力量 ≥2 次/周',
      '产出第 1 个工作里能用的小工具',
      '完成第 1 次出省（2–3 天，独自）',
      '累计读完 3 本',
      '建立 1 个线下接触点',
    ],
  },
  {
    k: 'g3',
    t: 'M7–M12 输出期',
    c: 's3',
    items: [
      '运动 ≥3 次/周并持续 8 周',
      '1 个可写进简历的成果',
      '出省累计 ≥2 次',
      '主动组织 1 次 2–3 人小聚',
      '累计读完 6 本',
      '完成年度复盘 + 六维均分 ≥70',
    ],
  },
]

/* ==================== renderers ==================== */
function renderStart(): void {
  let h = ''
  START_ITEMS.forEach((it, i) => {
    const id = 'start-' + i
    h +=
      '<label class="chk' + (S.checks[id] ? ' done' : '') + '"><input type="checkbox" data-check="' + id + '"' + (S.checks[id] ? ' checked' : '') + '><span class="tx"><b>' + esc(it[0]) + '</b></span><span class="meta">' + it[1] + '</span></label>'
  })
  el('startChecklist').innerHTML = h
}
function renderSafety(): void {
  let h = ''
  SAFETY.forEach((a) => {
    h +=
      '<div class="sys"><div class="h"><span>' + a[0] + ' ' + a[1] + '</span> <span class="badge p0">P0</span></div>' +
      '<div class="r"><b>做法</b> ' + a[2] + '</div><div class="r"><b>为什么</b> ' + a[3] + '</div><div class="r"><b>落地</b> ' + a[4] + '</div></div>'
  })
  el('safetyGrid').innerHTML = h
}
function renderExam(): void {
  let h = ''
  EXAM.forEach((x, i) => {
    h +=
      '<tr><td>' + x + '</td><td>' + (i < 5 ? '常规基线' : '可对比的长期指标') + '</td>' +
      '<td><div class="editable" data-exam="' + i + '-a" data-ph="填结果 / 日期"></div></td>' +
      '<td><div class="editable" data-exam="' + i + '-b" data-ph="M12 复测"></div></td></tr>'
  })
  el('examRows').innerHTML = h
}
function renderDailyReview(): void {
  let h = ''
  for (let i = 0; i < 7; i++) {
    h +=
      '<tr><td><div class="editable" data-note="d' + i + '0" data-ph="M/D"></div></td>' +
      '<td><div class="editable" data-note="d' + i + '1" data-ph="只写 1 件"></div></td>' +
      '<td><div class="editable" data-note="d' + i + '2" data-ph="保底/标准/加餐"></div></td>' +
      '<td><div class="editable" data-note="d' + i + '3" data-ph="x h"></div></td>' +
      '<td><div class="editable" data-note="d' + i + '4" data-ph="客观记录，不写感受"></div></td></tr>'
  }
  el('dailyReviewRows').innerHTML = h
}

function avg(o: any): number {
  let s = 0
  for (const k in o) {
    if (AXES.some((a) => a[1] === k)) s += Number(o[k])
  }
  return s / 6
}

function syncMetricInputs(k: string): void {
  ROOT.querySelectorAll('[data-metric="' + k + '"]').forEach((n: any) => {
    if (n.value !== String(S.metrics[k])) n.value = S.metrics[k]
  })
}
function renderStats(): void {
  const totalHeat = Object.keys(S.heat).filter((k) => S.heat[k] && S.heat[k] !== '0').length
  const startTasks = START_ITEMS.filter((_, i) => S.checks['start-' + i]).length
  const cards: any[] = [
    ['累计打勾', totalHeat, '格 / 84', '第一季热力图完成格数', 'accent'],
    ['今日起步', startTasks, '/ 6', '6 个 2 分钟动作已完成', 'green'],
    ['体重', null, 'kg', '目标 M12：61 kg（120–124 斤）', 'blue', 'weight'],
    ['日均手机', null, 'h', '先测基线，M3 降 1 小时', 'blue', 'phone'],
    ['读完', null, '本', 'M1:1 / M6:3 / M12:6', 'blue', 'books'],
    ['出省', null, '次', 'M6:1 / M12:≥2', 'blue', 'trips'],
    ['产出物', null, '个', 'M6:1 / M12:2–3', 'blue', 'outputs'],
    ['0:30 前睡', null, '天/周', '目标 ≥5 天', 'blue', 'sleep'],
  ]
  let h = ''
  cards.forEach((c) => {
    const val =
      c[1] !== null
        ? '<div class="v mono">' + c[1] + '<span class="u">' + c[2] + '</span></div>'
        : '<div class="v mono"><input type="number" step="0.5" data-metric="' + c[5] + '" value="' + S.metrics[c[5]] + '"><span class="u">' + c[2] + '</span></div>'
    h += '<div class="stat ' + (c[4] || '') + '"><div class="k">' + c[0] + '</div>' + val + '<div class="d">' + c[3] + '</div></div>'
  })
  el('statCards').innerHTML = h
  Object.keys(S.metrics).forEach(syncMetricInputs)
}
function renderRadar(): void {
  const cx = 200,
    cy = 178,
    R = 120,
    W = 400,
    H = 352
  function pt(i: number, v: number) {
    const a = -Math.PI / 2 + (i * Math.PI) / 3,
      r = (R * v) / 100
    return [cx + r * Math.cos(a), cy + r * Math.sin(a)]
  }
  function poly(vals: any[]) {
    return vals
      .map((v, i) =>
        pt(i, v)
          .map((x) => x.toFixed(1))
          .join(','),
      )
      .join(' ')
  }
  let s = '<svg viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="六维雷达图">'
  ;[25, 50, 75, 100].forEach((v) => {
    s += '<polygon points="' + poly([v, v, v, v, v, v]) + '" fill="' + (v === 100 ? '#fafcfd' : 'none') + '" stroke="#e4e9ee" stroke-width="1"/>'
  })
  AXES.forEach((a, i) => {
    const p = pt(i, 100)
    s += '<line x1="' + cx + '" y1="' + cy + '" x2="' + p[0].toFixed(1) + '" y2="' + p[1].toFixed(1) + '" stroke="#e4e9ee" stroke-width="1"/>'
    const l = pt(i, 126)
    let anchor = 'middle'
    if (l[0] < cx - 12) anchor = 'end'
    else if (l[0] > cx + 12) anchor = 'start'
    s += '<text x="' + l[0].toFixed(1) + '" y="' + (l[1] + 4).toFixed(1) + '" text-anchor="' + anchor + '" font-size="12" font-weight="600" fill="#5a6675">' + a[0] + '</text>'
    const n = pt(i, 111)
    s += '<text x="' + n[0].toFixed(1) + '" y="' + (n[1] + 4).toFixed(1) + '" text-anchor="middle" font-size="10.5" fill="#e07a3f" font-weight="700">' + S.scores[a[1]] + '</text>'
  })
  s += '<polygon points="' + poly(AXES.map((a) => TARGET[a[1]])) + '" fill="rgba(47,93,140,.07)" stroke="#2f5d8c" stroke-width="2" stroke-dasharray="5 4"/>'
  s += '<polygon points="' + poly(AXES.map((a) => S.scores[a[1]])) + '" fill="rgba(224,122,63,.22)" stroke="#e07a3f" stroke-width="2.5" stroke-linejoin="round"/>'
  AXES.forEach((a, i) => {
    const p = pt(i, S.scores[a[1]])
    s += '<circle cx="' + p[0].toFixed(1) + '" cy="' + p[1].toFixed(1) + '" r="3.6" fill="#e07a3f" stroke="#fff" stroke-width="1.5"/>'
  })
  s += '</svg>'
  el('radar').innerHTML = s
}
function renderSliders(): void {
  let h = ''
  AXES.forEach((a) => {
    h += '<div class="scorerow"><span>' + a[0] + '</span><input type="range" min="0" max="100" value="' + S.scores[a[1]] + '" data-score="' + a[1] + '"><span class="v" id="sv-' + a[1] + '">' + S.scores[a[1]] + '</span></div>'
  })
  el('scoreSliders').innerHTML = h
}
function renderMetricInputs(): void {
  const rows = [
    ['weight', '体重', 'kg'],
    ['phone', '日均手机', 'h'],
    ['books', '累计读完', '本'],
    ['trips', '累计出省', '次'],
    ['outputs', '产出物', '个'],
    ['sleep', '0:30 前睡', '天/周'],
  ]
  let h = ''
  rows.forEach((r) => {
    h += '<div class="kv"><span>' + r[1] + '</span><span><input type="number" step="0.5" style="width:86px;text-align:right" data-metric="' + r[0] + '" value="' + S.metrics[r[0]] + '"> <span class="small">' + r[2] + '</span></span></div>'
  })
  el('metricInputs').innerHTML = h
}

function heatStats() {
  let low = 0,
    std = 0,
    plus = 0,
    run = 0,
    best = 0
  for (let i = 0; i < 84; i++) {
    const v = S.heat[i]
    if (v === 'low') low++
    else if (v === 'std') std++
    else if (v === 'plus') plus++
    if (v && v !== '0') {
      run++
      if (run > best) best = run
    } else run = 0
  }
  return { total: low + std + plus, low, std, plus, best, pct: Math.round(((low + std + plus) / 84) * 100) }
}
function renderHeat(): void {
  let h = ''
  for (let w = 0; w < 12; w++) {
    h += '<div class="weekrow"><span class="wl">W' + (w + 1) + '</span><div class="heat">'
    for (let d = 0; d < 7; d++) {
      const i = w * 7 + d,
        v = S.heat[i] || ''
      h += '<div class="hcell ' + (v || '') + '" data-heat="' + i + '" title="第 ' + (w + 1) + ' 周 · 周' + '一二三四五六日'[d] + ' · ' + (v === 'low' ? '保底' : v === 'std' ? '标准' : v === 'plus' ? '加餐' : '未打勾') + '（点击切换）"></div>'
    }
    h += '</div></div>'
  }
  el('heatmap').innerHTML = h
  renderHeatStats()
}
function renderHeatStats(): void {
  const s = heatStats()
  const st = [
    ['累计完成', s.total + ' / 84', '格'],
    ['完成率', s.pct + '%', '第一季'],
    ['保底档', s.low + ' 次', '也算完成'],
    ['最长连续', s.best + ' 天', '仅展示，不考核'],
  ]
  el('heatStats').innerHTML = st
    .map((x) => '<div class="stat"><div class="k">' + x[0] + '</div><div class="v mono">' + x[1] + '</div><div class="d">' + x[2] + '</div></div>')
    .join('')
  renderStats()
}

function renderTasks(): void {
  let h = ''
  TASKS.forEach((g) => {
    h += '<div><h4>' + g.t + '</h4>'
    g.items.forEach((t, i) => {
      const id = g.k + '-' + i
      h += '<label class="chk' + (S.checks[id] ? ' done' : '') + '"><input type="checkbox" data-check="' + id + '"' + (S.checks[id] ? ' checked' : '') + '><span class="tx">' + esc(t) + '</span></label>'
    })
    h += '</div>'
  })
  el('taskGroups').innerHTML = h
}
function renderStageProgress(): void {
  let h = ''
  TASKS.forEach((g, i) => {
    let n = 0
    g.items.forEach((_, j) => {
      if (S.checks[g.k + '-' + j]) n++
    })
    const p = Math.round((n / g.items.length) * 100)
    h +=
      '<div class="progwrap"><div class="lab"><span>' + g.t + '</span><b class="mono">' + n + ' / ' + g.items.length + ' · ' + p + '%</b></div>' +
      '<div class="bar ' + (i === 0 ? 'o' : i === 1 ? '' : 'g') + '"><i style="width:' + p + '%"></i></div></div>'
  })
  el('stageProgress').innerHTML = h
}

function renderNotes(): void {
  ROOT.querySelectorAll('[data-note]').forEach((n: any) => {
    const v = S.notes[n.getAttribute('data-note')]
    if (v !== undefined && v !== null) n.innerHTML = esc(v).replace(/\n/g, '<br>')
  })
  ROOT.querySelectorAll('[data-exam]').forEach((n: any) => {
    const v = S.exam[n.getAttribute('data-exam')]
    if (v !== undefined && v !== null) n.innerHTML = esc(v).replace(/\n/g, '<br>')
  })
}

function lineChart(id: string, opts: any): void {
  const W = 680,
    H = 222,
    L = 42,
    R = 14,
    T = 14,
    B = 30
  const min = opts.min,
    max = opts.max
  const X = (m: number) => L + ((W - L - R) * m) / 12
  const Y = (v: number) => T + (H - T - B) * (1 - (v - min) / (max - min))
  let s = '<svg viewBox="0 0 ' + W + ' ' + H + '" role="img" aria-label="' + opts.label + '">'
  for (let k = 0; k <= 4; k++) {
    const v = min + ((max - min) * k) / 4,
      y = Y(v)
    s += '<line x1="' + L + '" y1="' + y.toFixed(1) + '" x2="' + (W - R) + '" y2="' + y.toFixed(1) + '" stroke="#eef2f5" stroke-width="1"/>'
    s += '<text x="' + (L - 8) + '" y="' + (y + 4).toFixed(1) + '" text-anchor="end" font-size="10.5" fill="#98a3ae">' + Math.round(v) + '</text>'
  }
  ;[0, 3, 6, 9, 12].forEach((m) => {
    s += '<text x="' + X(m).toFixed(1) + '" y="' + (H - 8) + '" text-anchor="middle" font-size="10.5" fill="#98a3ae">M' + m + '</text>'
  })
  s += '<polyline points="' + opts.plan.map((v: number, i: number) => X(i).toFixed(1) + ',' + Y(v).toFixed(1)).join(' ') + '" fill="none" stroke="#2f5d8c" stroke-width="2" stroke-dasharray="6 5" opacity=".8"/>'
  const pts = opts.actual.slice().sort((a: any, b: any) => a.m - b.m)
  if (pts.length > 1) {
    s += '<polyline points="' + pts.map((p: any) => X(p.m).toFixed(1) + ',' + Y(p.v).toFixed(1)).join(' ') + '" fill="none" stroke="#e07a3f" stroke-width="2.6" stroke-linejoin="round" stroke-linecap="round"/>'
  }
  pts.forEach((p: any) => {
    s += '<circle cx="' + X(p.m).toFixed(1) + '" cy="' + Y(p.v).toFixed(1) + '" r="3.8" fill="#e07a3f" stroke="#fff" stroke-width="1.5"/>'
    s += '<text x="' + X(p.m).toFixed(1) + '" y="' + (Y(p.v) - 9).toFixed(1) + '" text-anchor="middle" font-size="10" font-weight="700" fill="#b45a22">' + p.v + '</text>'
  })
  s += '</svg>'
  el(id).innerHTML = s
}
function renderCharts(): void {
  const a = avg(S.scores),
    t = avg(TARGET)
  const planS: number[] = [],
    planW: number[] = []
  for (let i = 0; i <= 12; i++) {
    planS.push(+(a + ((t - a) * i) / 12).toFixed(1))
    planW.push(+(65 - (4 * i) / 12).toFixed(1))
  }
  const keys = Object.keys(S.monthly)
  const actualS: any[] = [],
    actualW: any[] = []
  keys.forEach((k) => {
    const m = Number(k),
      o = S.monthly[k]
    if (o && o.score != null && o.score !== '') actualS.push({ m, v: Number(o.score) })
    if (o && o.weight != null && o.weight !== '') actualW.push({ m, v: Number(o.weight) })
  })
  lineChart('chartScore', { plan: planS, actual: actualS, min: 0, max: 100, label: '综合分趋势' })
  lineChart('chartWeight', { plan: planW, actual: actualW, min: 54, max: 70, label: '体重趋势' })
  let h = '<table class="tbl"><thead><tr><th>月</th><th>综合分</th><th>体重 kg</th><th></th></tr></thead><tbody>'
  keys
    .sort((x, y) => Number(x) - Number(y))
    .forEach((k) => {
      const o = S.monthly[k]
      h += '<tr><td>M' + k + '</td><td class="mono">' + (o.score || '—') + '</td><td class="mono">' + (o.weight || '—') + '</td><td><button class="btn" data-mdel="' + k + '" style="padding:2px 8px;font-size:11px">删除</button></td></tr>'
    })
  h += '</tbody></table>'
  el('mTable').innerHTML = h
}

function addMonths(date: string, n: number): string {
  let d = new Date(date + 'T00:00:00')
  if (isNaN(d.getTime())) d = new Date()
  d.setMonth(d.getMonth() + n)
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0')
}
function renderDates(): void {
  const sd = S.startDate || '2026-11-20'
  const si = el('startDate')
  if (si) si.value = sd
  const today = new Date()
  const d0 = new Date(sd + 'T00:00:00')
  const days = isNaN(d0.getTime()) ? 1 : Math.max(1, Math.floor((+today - +d0) / 86400000) + 1)
  el('dayCount').textContent = 'Day ' + days
  const end = new Date(today.getFullYear(), 11, 31)
  el('yearLeft').textContent = Math.max(0, Math.ceil((+end - +today) / 86400000) + 1) + ' 天'
  const ms = [
    ['M3 · 通电期验收', 3],
    ['M6 · 加载期验收', 6],
    ['M12 · 输出期验收', 12],
  ]
  el('milestoneDates').innerHTML = ms.map((m) => '<div class="kv"><span>' + m[0] + '</span><span>' + addMonths(sd, Number(m[1])) + '</span></div>').join('')
}
function renderAll(): void {
  renderStats()
  renderRadar()
  renderHeat()
  renderStageProgress()
  renderCharts()
  renderDates()
}

/* ==================== events ==================== */
let dragging = false
let dragVal: any = null

function applyHeat(i: string, v: string, quiet: boolean): void {
  if (v) S.heat[i] = v
  else delete S.heat[i]
  const c = ROOT.querySelector('[data-heat="' + i + '"]')
  if (c) c.className = 'hcell ' + (v || '')
  save()
  if (!quiet) renderHeatStats()
}

function bindEvents(): () => void {
  const root = ROOT as HTMLElement
  const removers: Array<() => void> = []
  function on(target: any, type: string, handler: any, options?: any): void {
    target.addEventListener(type, handler, options)
    removers.push(() => target.removeEventListener(type, handler, options))
  }

  on(root, 'change', (e: any) => {
    const t = e.target
    if (t.hasAttribute('data-check')) {
      S.checks[t.getAttribute('data-check')] = t.checked
      save()
      t.closest('.chk').classList.toggle('done', t.checked)
      renderStageProgress()
      renderStats()
    }
    if (t.hasAttribute('data-metric')) {
      S.metrics[t.getAttribute('data-metric')] = Number(t.value)
      save()
      renderStats()
    }
    if (t.id === 'startDate') {
      S.startDate = t.value
      save()
      renderDates()
    }
    if (t.hasAttribute('data-score')) {
      S.scores[t.getAttribute('data-score')] = Number(t.value)
      save()
      el('sv-' + t.getAttribute('data-score')).textContent = t.value
      renderRadar()
      renderCharts()
    }
  })
  on(root, 'input', (e: any) => {
    const t = e.target
    if (t.hasAttribute('data-score')) {
      S.scores[t.getAttribute('data-score')] = Number(t.value)
      el('sv-' + t.getAttribute('data-score')).textContent = t.value
      renderRadar()
    }
    if (t.hasAttribute('data-note')) {
      S.notes[t.getAttribute('data-note')] = t.innerText
      save()
    }
    if (t.hasAttribute('data-exam')) {
      S.exam[t.getAttribute('data-exam')] = t.innerText
      save()
    }
  })

  /* heatmap click + drag */
  on(root, 'mousedown', (e: any) => {
    const c = e.target.closest('[data-heat]')
    if (!c) return
    dragging = true
    const i = c.getAttribute('data-heat')
    const order: any = { '': 'low', low: 'std', std: 'plus', plus: '', '0': 'low' }
    dragVal = order[S.heat[i] || ''] || ''
    applyHeat(i, dragVal, false)
    e.preventDefault()
  })
  on(root, 'mouseover', (e: any) => {
    if (!dragging || dragVal === null) return
    const c = e.target.closest('[data-heat]')
    if (c) applyHeat(c.getAttribute('data-heat'), dragVal, true)
  })
  on(window, 'mouseup', () => {
    if (dragging) renderHeatStats()
    dragging = false
    dragVal = null
  })

  /* month record */
  on(el('mSave'), 'click', () => {
    const m = Number(el('mMonth').value),
      sc = Number(el('mScore').value),
      w = Number(el('mWeight').value)
    if (!(m >= 1 && m <= 12)) return
    S.monthly[m] = { score: sc, weight: w }
    save()
    renderCharts()
  })
  on(root, 'click', (e: any) => {
    const b = e.target.closest('[data-mdel]')
    if (b) {
      delete S.monthly[b.getAttribute('data-mdel')]
      save()
      renderCharts()
    }
  })

  /* data management */
  on(el('btnExport'), 'click', () => {
    const blob = new Blob([JSON.stringify(S, null, 2)], { type: 'application/json' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob)
    a.download = 'reboot2026-' + new Date().toISOString().slice(0, 10) + '.json'
    a.click()
    setTimeout(() => URL.revokeObjectURL(a.href), 1000)
  })
  on(el('btnImport'), 'click', () => el('fileInput').click())
  on(el('fileInput'), 'change', (e: any) => {
    const f = e.target.files[0]
    if (!f) return
    const r = new FileReader()
    r.onload = async () => {
      try {
        const o = JSON.parse(String(r.result))
        const next = normalizeState(o)
        revision++
        await OPTS.persist(next)
        if (ROOT !== root) return
        S = next
        rerenderAll()
        if (OPTS.onSaved) OPTS.onSaved(cloneState(S))
      } catch (err) {
        alert('文件解析或保存失败，请确认备份文件后重试。')
      }
    }
    r.readAsText(f)
    e.target.value = ''
  })
  on(el('btnPrint'), 'click', () => window.print())
  on(el('btnReset'), 'click', async () => {
    if (!confirm('确定清空全部打卡、勾选与复盘记录？此操作不可撤销。')) return
    if (!confirm('再确认一次：建议先点「导出进度 JSON」备份。仍要清空吗？')) return
    try {
      const res = await OPTS.reset()
      if (ROOT !== root) return
      revision++
      clearTimeout(persistTimer)
      S = normalizeState(res && res.state ? res.state : {})
      rerenderAll()
      if (OPTS.onSaved) OPTS.onSaved(cloneState(S))
    } catch (err) {
      /* 错误提示统一由拦截器处理 */
    }
  })

  if (!OPTS.embedded) on(window, 'scroll', onScroll, { passive: true })
  return () => {
    removers.forEach((remove) => remove())
    dragging = false
    dragVal = null
  }
}

function rerenderAll(): void {
  renderStart()
  renderExam()
  renderDailyReview()
  renderTasks()
  renderSliders()
  renderMetricInputs()
  renderNotes()
  renderAll()
}

let navLinks: any[] = []
let secs: any[] = []
function onScroll(): void {
  if (!navLinks.length) {
    navLinks = Array.prototype.slice.call(ROOT.querySelectorAll('#nav a'))
    secs = navLinks.map((a) => ROOT.querySelector(a.getAttribute('href')))
  }
  const y = window.scrollY + 120
  let idx = 0
  secs.forEach((s, i) => {
    if (s && s.offsetTop <= y) idx = i
  })
  navLinks.forEach((a, i) => a.classList.toggle('active', i === idx))
  const act = navLinks[idx]
  if (act && window.innerWidth <= 1080) {
    const nav = el('nav')
    if (nav && (act.offsetLeft < nav.scrollLeft || act.offsetLeft + act.offsetWidth > nav.scrollLeft + nav.clientWidth)) {
      nav.scrollLeft = act.offsetLeft - nav.clientWidth / 2
    }
  }
}

/** 页面挂载后调用：注入服务端状态并完成首次渲染。 */
export function initRebootPlan(root: HTMLElement, opts: any): () => void {
  if (cleanupCurrent) cleanupCurrent()
  ROOT = root
  OPTS = opts
  revision++
  if (opts.scoring && opts.scoring.target) TARGET = Object.assign({}, TARGET, opts.scoring.target)
  if (opts.scoring && opts.scoring.base) BASE = Object.assign({}, BASE, opts.scoring.base)
  S = normalizeState(opts.state)
  cleanupEvents = bindEvents()

  navLinks = []
  secs = []

  const mm = el('mMonth')
  if (mm && mm.options.length === 0) {
    for (let i = 1; i <= 12; i++) {
      const o = document.createElement('option')
      o.value = String(i)
      o.textContent = 'M' + i
      mm.appendChild(o)
    }
  }

  renderSafety()
  rerenderAll()
  if (!opts.embedded) onScroll()

  let active = true
  const cleanup = () => {
    if (!active) return
    active = false
    revision++
    clearTimeout(saveTimer)
    clearTimeout(persistTimer)
    if (cleanupEvents) cleanupEvents()
    cleanupEvents = null
    navLinks = []
    secs = []
    if (ROOT === root) {
      ROOT = null
      S = null
      OPTS = null
    }
    if (cleanupCurrent === cleanup) cleanupCurrent = null
  }
  cleanupCurrent = cleanup
  return cleanup
}

/** 用 Portal 已持久化的最新状态替换内部状态，不再触发一次旧状态保存。 */
export function syncRebootPlanState(root: HTMLElement, state: any): void {
  if (ROOT !== root || !S) return
  revision++
  clearTimeout(saveTimer)
  clearTimeout(persistTimer)
  S = normalizeState(state)
  rerenderAll()
}

export function getRebootPlanState(root: HTMLElement): any {
  return ROOT === root && S ? cloneState(S) : null
}
