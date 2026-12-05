<template>
  <div ref="rootEl" class="reboot-page" :class="{ 'reboot-embedded': embedded }">
<div class="layout">

<aside v-show="!embedded">
  <div class="brand">REBOOT / 2026<b>人生重启计划</b></div>
  <ul class="navlist" id="nav">
    <li><a href="#start"><span class="num">00</span>今天就能做</a></li>
    <li><a href="#dashboard"><span class="num">01</span>总览看板</a></li>
    <li><a href="#diagnosis"><span class="num">02</span>现状诊断</a></li>
    <li><a href="#problems"><span class="num">03</span>核心问题拆解</a></li>
    <li><a href="#goals"><span class="num">04</span>3/6/12月目标</a></li>
    <li><a href="#daily"><span class="num">05</span>每日执行计划</a></li>
    <li><a href="#weekly"><span class="num">06</span>每周执行计划</a></li>
    <li><a href="#build"><span class="num">07</span>能力建设</a></li>
    <li><a href="#social"><span class="num">08</span>阅历与旅行</a></li>
    <li><a href="#check"><span class="num">09</span>检查方案</a></li>
    <li><a href="#review"><span class="num">10</span>复盘表</a></li>
    <li><a href="#reward"><span class="num">11</span>奖励制度</a></li>
    <li><a href="#safety"><span class="num">12</span>防放弃机制</a></li>
    <li><a href="#tracking"><span class="num">13</span>进度追踪</a></li>
  </ul>
  <div class="sidefoot">全部数据仅保存在个人空间数据库，仅本人可见。登录后多端同步。<br>建议用 Chrome / Edge 打开。</div>
</aside>

<main>

<!-- ============ HERO ============ -->
<div v-show="!embedded" class="hero">
  <div class="eyebrow">PERSONAL REBOOT SYSTEM · V1.0</div>
  <h1>人生重启计划</h1>
  <p class="lead">不靠意志力，靠一套「低启动成本 + 看得见反馈」的系统。</p>
  <p class="sub">把近 10 年重复的 3600 天，改成 12 个月里 6 条可测量的曲线。目标不是变成另一个人，是把原来那个学得快、坐得住、有耐心的自己重新调用出来。</p>
  <div class="chips">
    <span class="chip">1994 年生 · 32 岁</span>
    <span class="chip">168cm / 130 斤</span>
    <span class="chip">信息化从业 · 约 8 年</span>
    <span class="chip">未婚 · 无对象</span>
    <span class="chip">自有住房（2021 父母付首付）</span>
    <span class="chip">家境一般</span>
    <span class="chip">起点：焦虑 / 执行力低 / 手机依赖</span>
  </div>
  <div class="hero-stats">
    <div><div class="v" id="dayCount">Day 1</div><div class="k">重启第 N 天</div></div>
    <div><div class="v" id="yearLeft">—</div><div class="k">2026 剩余天数</div></div>
    <div><div class="v">84</div><div class="k">第一季打卡格（12周）</div></div>
    <div><div class="v">6</div><div class="k">可测量维度</div></div>
  </div>
</div>

<!-- ============ 00 今天就能做 ============ -->
<section id="start" v-show="inGroup('start', 'daily', 'weekly')">
  <div class="sec-head"><span class="sec-no">00 / START</span><h2>今天就能做：6 个 2 分钟动作</h2><div class="desc">先发生，再谈感受 · 全部 P0</div></div>
  <div class="card">
    <p class="hint">这一页是整份计划里最重要的部分。低执行力状态下，任何「想清楚再开始」都会变成不开始。以下 6 件事每件 ≤2 分钟，<b>做完就允许停</b>，不要求有状态、不要求有感觉，只要求「发生过」。</p>
    <div id="startChecklist"></div>
    <div class="note acc"><b>规则：</b>今天只要打勾 ≥1 个，就算重启成功启动。剩下的 12 个月计划，都是从这 1 个勾里长出来的，而不是反过来。</div>
  </div>
</section>

<!-- ============ 01 总览看板 ============ -->
<section id="dashboard" v-show="inGroup('dashboard', 'check', 'tracking')">
  <div class="sec-head"><span class="sec-no">01 / DASHBOARD</span><h2>总览看板</h2><div class="desc">数字可直接点击修改，自动保存</div></div>
  <div class="grid4" style="margin-bottom:16px" id="statCards"></div>
  <div class="grid2">
    <div class="chartbox">
      <div class="t">六维状态雷达</div>
      <div class="s">橙色＝当前基线　蓝色虚线＝12 个月目标（在「进度追踪」里可拖动调整）</div>
      <div id="radar"></div>
      <div class="legend"><span><i style="background:rgba(224,122,63,.55)"></i>当前</span><span><i style="background:#2f5d8c"></i>12 月目标</span></div>
    </div>
    <div class="card" style="margin:0">
      <h3>阶段验收进度</h3>
      <p class="hint">由「进度追踪」里的阶段任务清单自动计算。</p>
      <div id="stageProgress"></div>
      <h4>启动日与验收日</h4>
      <div style="display:flex;gap:9px;align-items:center;flex-wrap:wrap;margin-bottom:10px">
        <span class="small">启动日</span><input type="date" id="startDate" style="font-size:12.5px">
      </div>
      <div id="milestoneDates"></div>
      <h4>本周唯一重点</h4>
      <div class="editable" data-note="weekFocus" data-ph="写一句本周只盯的事（例如：只做 3 件事，其他冻结）">只做 3 件事，其他全部冻结。</div>
      <div class="small" style="margin-top:8px">状态标记：<span class="badge p0">P0 立刻</span> <span class="badge p1">P1 第 2 月起</span> <span class="badge p2">P2 暂冻结</span></div>
    </div>
  </div>
  <div class="note ok"><b>看板的用法：</b>每周日只花 10 分钟更新一次数字，其余时间不看、不评判、不因为某天没做而修改历史。看板是仪表盘，不是成绩单。</div>
</section>

<!-- ============ 02 现状诊断 ============ -->
<section id="diagnosis" v-show="inGroup('diagnosis', 'problems', 'goals')">
  <div class="sec-head"><span class="sec-no">02 / DIAGNOSIS</span><h2>现状诊断</h2><div class="desc">只写证据，不下道德判断</div></div>
  <div class="card">
    <h3>六维体检表</h3>
    <p class="hint">评分是主观基线（0–100），不是能力定论。用途只有一个：12 个月后能拿同一把尺子复测。</p>
    <table class="tbl">
      <thead><tr><th>维度</th><th>来自自述的客观证据</th><th>判断</th><th>基线</th><th>优先级</th></tr></thead>
      <tbody>
        <tr><td>活力 / 体能</td><td>168cm 由 110 斤 → 130 斤；无运动习惯；周末躺平；工作日两点一线</td><td>BMI≈23.0，仍在正常区间（18.5–23.9），<b>不是肥胖问题</b>；真正的问题是 8 年 +20 斤、零心肺负荷、精力储备下降，属「久坐型体能衰退」</td><td class="mono">35</td><td><span class="badge p0">P0</span></td></tr>
        <tr><td>心力 / 情绪</td><td>焦虑、耐心被消耗、自信被消耗、看书难进入状态</td><td>长期低剂量挫败累积，不是意志力缺陷；情绪电量低会直接抬高一切任务的启动成本</td><td class="mono">30</td><td><span class="badge p0">P0</span></td></tr>
        <tr><td>执行力</td><td>思想多行动少、缺乏执行力、近 10 年像重复 3600 天</td><td>启动阈值过高：想的是「整件事」，卡在第一步；缺的不是计划，是「第一步的物理尺寸」</td><td class="mono">25</td><td><span class="badge p0">P0</span></td></tr>
        <tr><td>自信力</td><td>初中及高一名列前茅、记忆力好；高中后成绩中等；大学偏离专业</td><td><b>被低估的资产</b>：你证明过自己能学好。底层硬件没坏，是调用通道被堵住</td><td class="mono">30</td><td><span class="badge p1">P1</span></td></tr>
        <tr><td>专业能力</td><td>毕业后从事信息化工作约 8 年；大学偏离专业</td><td>有完整行业履历但缺少「可展示的产出物」，经验没有被显性化；这是最容易补的一维</td><td class="mono">45</td><td><span class="badge p1">P1</span></td></tr>
        <tr><td>社会阅历</td><td>毕业以来未出省旅游、人情世故不足、未婚无对象</td><td>体验样本量不足，而非「性格有缺陷」；社交回路因为缺少场景而萎缩</td><td class="mono">25</td><td><span class="badge p1">P1</span></td></tr>
      </tbody>
    </table>
    <div class="note"><b>底盘（别把它读成「一无所有」）：</b>有独立居住条件、有稳定职业、有 8 年行业履历、有父母支持过的事实。这些是重启的地面，不是需要重建的地基。方案要做的是在地面上装发动机，不是先拆房子。</div>
  </div>

  <div class="grid2">
    <div class="card">
      <h3>人生时间线 · 2009 → 2026</h3>
      <p class="hint">橙点＝为外部变量调整轨道的节点；绿点＝重启起点。</p>
      <div class="tl">
        <div class="item"><div class="yr">1994</div><div class="it">出生</div></div>
        <div class="item"><div class="yr">2009 · 15 岁</div><div class="it">上高中</div><div class="dc">初中名列前茅、记忆力好 —— 这是「我能学好」的原始证据</div></div>
        <div class="item hi"><div class="yr">2010 · 高一</div><div class="it">因单恋留级一年</div><div class="dc">第一次把轨道交给外部变量；此后成绩由前列转中等</div></div>
        <div class="item hi"><div class="yr">高三</div><div class="it">恋爱、买剑纪念；分手后剑也丢失</div><div class="dc">投入过、也失去过，说明不是冷漠的人</div></div>
        <div class="item"><div class="yr">高考失利</div><div class="it">复读一年</div><div class="dc">多花了一年，但仍然上了大学 —— 有韧性</div></div>
        <div class="item"><div class="yr">2014 · 20 岁</div><div class="it">上大学，专业偏离</div></div>
        <div class="item hi"><div class="yr">2017 · 23 岁</div><div class="it">彻底分手</div><div class="dc">一段长期关系结束</div></div>
        <div class="item"><div class="yr">2018 · 24 岁</div><div class="it">毕业 · 168cm / 110 斤</div><div class="dc">进入信息化行业</div></div>
        <div class="item"><div class="yr">2021</div><div class="it">父母付首付买房</div><div class="dc">家庭给到的实质支持</div></div>
        <div class="item"><div class="yr">2018 – 2026</div><div class="it">上班 → 下班 → 周末刷手机</div><div class="dc">约 3600 天，低差异循环；体重 110 → 130 斤</div></div>
        <div class="item now"><div class="yr">2026 · 32 岁</div><div class="it">重启起点</div><div class="dc">焦虑、执行力低、思想停滞；但底盘完整、能力未失效</div></div>
      </div>
      <div class="note acc" style="margin-bottom:0"><b>一句克制的话：</b>几次为感情调整轨道，说明你有投入的能力，问题从来不是「不够认真」，而是把方向盘交给了外部变量。这次把方向盘拿回来，并且用可测的指标当导航，而不是用情绪。</div>
    </div>
    <div class="card">
      <h3>三条诊断结论</h3>
      <div class="grid3" style="grid-template-columns:1fr;gap:10px">
        <div class="sys"><div class="h">① 坏的不是能力，是「调用通道」 <span class="badge p0">P0</span></div><div class="r">初中/高一名列前茅、记忆力好，是硬证据。现在的「看不进书」不是记忆力退化，而是注意力被 15 秒一次的即时反馈重新驯化。<b>所以第一阶段不补知识，只修通道</b>：缩短任务尺寸、移走手机、恢复连续 10 分钟的专注。</div></div>
        <div class="sys"><div class="h">② 真问题是「反馈回路断裂」 <span class="badge p0">P0</span></div><div class="r">健康的循环是「我做了 → 有可见变化 → 我更愿意做」。上班下班与刷手机提供的是零反馈循环：做了，也看不见任何东西留下。于是耐心和自信不是被某件大事击碎的，是被 3600 天没有回响慢慢磨掉的。</div></div>
        <div class="sys"><div class="h">③ 「近 10 年像一天」有明确机制 <span class="badge p1">P1</span></div><div class="r">大脑按「新鲜事件」归档记忆，缺少差异点的日子会被压缩成一段。解法不是去做大事，而是<b>每周人为制造 1 个可归档的差异点</b>：一趟没走过的路、一家没进过的店、一次和陌生人的短交流、一次出省。这正是「阅历模块」的设计依据。</div></div>
      </div>
      <h4>诊断一句话</h4>
      <div class="note warn" style="margin-bottom:10px">不是懒、不是废了、不是追不上了。是<b>能量低 + 注意力被截流 + 第一步太大 + 做了没回响</b>这四个可修的机械故障叠加。机械故障用机械办法修，不需要先「振作起来」。</div>
      <div class="note ok" style="margin-bottom:0"><b>自信怎么回来（不靠自我暗示）：</b>只靠三样能积累的东西 —— ① 可对比的身体数据（体重 / 腰围 / 连续运动时长）；② 可展示的产出物（工具 / 文档 / 成果）；③ 可回忆的经历（出省、独自处理一次意外）。这三样正好对应本页的健身、专业、旅行三条线。自信是它们的副产品，不是一项需要单独「建立」的心理任务。</div>
    </div>
  </div>
</section>

<!-- ============ 03 核心问题拆解 ============ -->
<section id="problems" v-show="inGroup('diagnosis', 'problems', 'goals')">
  <div class="sec-head"><span class="sec-no">03 / ROOT CAUSE</span><h2>核心问题拆解</h2><div class="desc">一个根因，四个可干预子系统</div></div>
  <div class="card">
    <div class="rootbox">根因：反馈回路断裂 <span>— 长期缺少「行动 → 可见变化 → 继续行动」的正循环，被零反馈循环取代</span></div>
    <div class="sysgrid">
      <div class="sys"><div class="h">⚡ 能量系统 <span class="badge p0">P0</span></div><div class="r"><b>表现</b> 下班只想躺、周末废掉</div><div class="r"><b>机制</b> 久坐 + 睡眠晚 + 无心肺负荷 → 电量本身就低</div><div class="r"><b>干预</b> 先充电：睡眠锚点 + 每天 10–20 分钟快走（不谈减肥、不谈强度）</div></div>
      <div class="sys"><div class="h">🎯 注意力系统 <span class="badge p0">P0</span></div><div class="r"><b>表现</b> 沉迷手机、看书进不去</div><div class="r"><b>机制</b> 高频即时反馈抬高了「无聊耐受阈值」</div><div class="r"><b>干预</b> 物理隔离（进门手机进盒）+ 10 分钟纸质阅读脱敏，不靠「忍住不看」</div></div>
      <div class="sys"><div class="h">🚪 启动系统 <span class="badge p0">P0</span></div><div class="r"><b>表现</b> 想得多、动不了</div><div class="r"><b>机制</b> 脑内任务以「整体」呈现，启动成本 &gt; 当前动机</div><div class="r"><b>干预</b> 2 分钟起步 + 三档弹性 + if-then 预案，把第一步缩到不需要动机</div></div>
      <div class="sys"><div class="h">📈 反馈系统 <span class="badge p0">P0</span></div><div class="r"><b>表现</b> 做几天就停、觉得没意义</div><div class="r"><b>机制</b> 无记录、无里程碑、无奖励，变化不可见</div><div class="r"><b>干预</b> 每格打勾 + 周/月复盘 + 四层奖励 + 可展示产出物</div></div>
    </div>
    <div class="note"><b>为什么不是「不够自律」：</b>自律是结果，不是原因。上面四项都是环境与设计问题，改设计比改人便宜得多。前 30 天不要求你变得更自律，只要求系统替你把阻力降下来。</div>
  </div>

  <div class="grid2">
    <div class="card">
      <h3>认知陷阱 → 可操作改写</h3>
      <p class="hint">这些自我叙事会直接抬高启动成本。右边不是安慰，是替换成可执行的句子。</p>
      <table class="tbl">
        <thead><tr><th>自动冒出来的话</th><th>替换成</th></tr></thead>
        <tbody>
          <tr><td>「我变懒了」</td><td>「启动阈值被抬高了，把第一步缩到 2 分钟」</td></tr>
          <tr><td>「我意志力不行」</td><td>「意志力是消耗品，改用环境和默认设置」</td></tr>
          <tr><td>「近 10 年白过了」</td><td>「有房、有工作、有 8 年履历；遗憾是真的，但底盘也是真的」</td></tr>
          <tr><td>「追不上同龄人了」</td><td>「不追模糊的『同龄人平均值』，只追 12 个月前自己的 6 个可测指标」</td></tr>
          <tr><td>「我要开始看书 / 健身 / 学习」</td><td>「今晚 21:30 读 2 页，读完就合上」</td></tr>
          <tr><td>「又没做到，我真差」</td><td>「触发条件是什么？加班 / 手机 / 太晚？下周只改这 1 个变量」</td></tr>
        </tbody>
      </table>
    </div>
    <div class="card">
      <h3>优先级矩阵</h3>
      <p class="hint">横轴＝启动难度，纵轴＝对全局的影响。低执行力状态下，<b>先做容易且影响大的</b>，其余一律冻结。</p>
      <div class="matrix">
        <div></div><div class="hd">启动容易</div><div class="hd">启动困难</div>
        <div class="rh">影响<br>大</div>
        <div class="cell c1"><div class="ct">✅ 前 30 天只做这 3 件 <span class="badge b-green">P0</span></div><ul>
          <li>睡眠锚点 + 每天出门走 10 分钟</li>
          <li>进门手机进盒（物理隔离）</li>
          <li>1 个 2 分钟微习惯 + 每日打 1 个勾</li>
        </ul></div>
        <div class="cell c2"><div class="ct">📅 第 2 个月起解锁 <span class="badge b-blue">P1</span></div><ul>
          <li>工作里能用的 1 个小工具（专业能力）</li>
          <li>出省 1 次（阅历）</li>
          <li>居家力量训练</li>
        </ul></div>
        <div class="rh">影响<br>小</div>
        <div class="cell c3"><div class="ct">⚠️ 准备感陷阱 <span class="badge p2">冻结</span></div><ul>
          <li>研究最好的书单 / 训练计划</li>
          <li>买装备、办健身卡、报课</li>
          <li>把计划表做得更漂亮</li>
        </ul></div>
        <div class="cell c4"><div class="ct">🚫 明确不做 <span class="badge p2">冻结</span></div><ul>
          <li>同时开始 5 个习惯</li>
          <li>制定「脱单 / 收入」硬指标</li>
          <li>每天写长篇自省</li>
        </ul></div>
      </div>
      <div class="note warn" style="margin-bottom:0"><b>冻结清单（前 30 天）：</b>报课、办卡、买装备、列宏大书单、做更完美的计划表、同时启动多个习惯。这些会带来「我在变好」的错觉，却消耗掉真正用于行动的电量。</div>
    </div>
  </div>
</section>

<!-- ============ 04 阶段目标 ============ -->
<section id="goals" v-show="inGroup('diagnosis', 'problems', 'goals')">
  <div class="sec-head"><span class="sec-no">04 / ROADMAP</span><h2>3 / 6 / 12 个月阶段目标</h2><div class="desc">每段都有可测指标、验收标准与降级线</div></div>
  <div class="stage">
    <div class="stagecard s1"><div class="ph">PHASE 01 · M1–M3</div><h4>通电期：恢复启动</h4><div class="core">不追结果，只追「不断签率」。让身体有电、注意力回笼、每天留下一格可见记录。</div><div class="verify">验收：连续 4 周保住「最低版本」</div></div>
    <div class="stagecard s2"><div class="ph">PHASE 02 · M4–M6</div><h4>加载期：能力 + 样本</h4><div class="core">把学习绑定到工作产出，恢复一次独自出省。从「打卡」转向「有东西可以拿出来」。</div><div class="verify">验收：1 个可展示产出物 + 1 次出省</div></div>
    <div class="stagecard s3"><div class="ph">PHASE 03 · M7–M12</div><h4>输出期：赢回叙事</h4><div class="core">习惯固化、成果写进简历、阅历样本成规模，开始主动组织而不是被动参加。</div><div class="verify">验收：拿出 5 件「2026 年前没有的东西」</div></div>
  </div>
  <div class="card">
    <table class="tbl">
      <thead><tr><th style="width:90px">阶段</th><th>可测指标（当前 → 目标）</th><th>关键动作</th><th>验收标准</th><th>降级线</th></tr></thead>
      <tbody>
        <tr><td><span class="badge p0">M1–M3</span><br><span class="small">通电期</span></td>
          <td>每日打勾率 ≥ 70% 天数<br>每周出门走动 ≥ 3 次<br>睡眠 0:30 前 ≥ 5 天/周<br>手机日均：先测基线，再降 1 小时（不硬压）<br>读完 1 本薄书<br>体重 130 → 126 斤（顺带，不主攻）</td>
          <td>只做「3 件事」；每日 21:30 的 15 分钟块；周日 10 分钟复盘；手机进门进盒；鞋子放门口</td>
          <td>连续 4 周没有出现「整周 0 勾」；能说出至少 3 个「这周和上周不一样」的点</td>
          <td>状态差时只做保底档（下楼 5 分钟 + 打 1 个勾），<b>断签不清零</b></td></tr>
        <tr><td><span class="badge p1">M4–M6</span><br><span class="small">加载期</span></td>
          <td>连续快走/慢跑 30 分钟不喘；俯卧撑 ≥ 15 个<br>居家力量 ≥ 2 次/周<br>累计读完 3 本<br>产出 1 个工作里能用的小工具<br>出省 1 次（2–3 天，独自）<br>体重 126 → 122 斤</td>
          <td>学习绑定工作产出（学完立刻用上）；第一次独自旅行，订票/订房/行程全自己来；建立 1 个线下接触点</td>
          <td>存在 1 个可展示物：工具 / 文档 / 游记 / 体检对比，任选其 1；月复盘 100% 完成</td>
          <td>工具可缩小到「自动化 1 张周报」；旅行可缩短为 2 天 1 夜邻省</td></tr>
        <tr><td><span class="badge b-green">M7–M12</span><br><span class="small">输出期</span></td>
          <td>运动 ≥ 3 次/周并持续 8 周<br>体重稳定 120–124 斤，腰围/静息心率下降<br>累计读完 6 本<br>1 个可写进简历的成果<br>出省累计 ≥ 2 次<br>六维自评均分 ≥ 70</td>
          <td>从「打卡」转「作品 / 经历」；主动发起 1 次 2–3 人小聚；做一次完整年度复盘并定下一年</td>
          <td>能列出 5 件 2026 年之前没有的东西，且每件都有日期与证据</td>
          <td>允许把任一指标下调一档，<b>但不允许取消条目</b></td></tr>
      </tbody>
    </table>
    <div class="grid2" style="margin-top:16px">
      <div>
        <h4>12 个月后要拿出的 5 件东西</h4>
        <ul class="tight">
          <li>1 份可对比的体检 / 体能数据（体重、腰围、静息心率、连续运动时长）</li>
          <li>1 个能演示、能写进简历的工作产出物</li>
          <li>2 次出省的记录（照片、行程、遇到的人和事）</li>
          <li>1 张 84 格以上的打卡热力图 + 12 张月复盘</li>
          <li>1 个稳定的线下接触点（球局 / 兴趣班 / 固定饭局，任选）</li>
        </ul>
      </div>
      <div>
        <h4>「追上同龄人」的重新定义</h4>
        <p class="hint">把模糊的追赶对象，换成可控制的对照表。焦虑大多来自拿不可控项去比。</p>
        <table class="tbl">
          <thead><tr><th>可控（写进计划）</th><th>不可控（不设 KPI）</th></tr></thead>
          <tbody><tr><td>体能指标、专注时长、读书本数、产出物、出行次数、打勾率</td><td>婚姻 / 脱单、收入绝对值、他人评价、房价、同龄人的进度</td></tr></tbody>
        </table>
        <div class="note ok" style="margin-bottom:0">婚恋不列入指标：不因为「无对象」加任务，只做「扩大线下样本 + 恢复状态」这两件可控事。状态回来后它更可能自然发生，把它写成 KPI 只会再制造一次挫败。</div>
      </div>
    </div>
  </div>
</section>

<!-- ============ 05 每日执行计划 ============ -->
<section id="daily" v-show="inGroup('start', 'daily', 'weekly')">
  <div class="sec-head"><span class="sec-no">05 / DAILY</span><h2>每日执行计划</h2><div class="desc">锚点式，不是分钟级压榨</div></div>
  <div class="card">
    <h3>工作日锚点表</h3>
    <p class="hint">低执行力人群最怕满格计划表：错一格就觉得全盘失败。这里只设 6 个「锚点」，锚点之间可以自由留白。</p>
    <div class="sched">
      <div class="hh">起床后<br>3 min</div><div class="aa">喝水 + 拉开窗帘 + 在纸上写今天 3 件事</div><div class="bb">不称重（体重每周固定一次即可，避免每天被数字牵动情绪）</div>
      <div class="hh">通勤</div><div class="aa">短视频换成 1 段播客 / 音乐 / 有声书</div><div class="bb">最低版本：只要没打开短视频 App 就算达标</div>
      <div class="hh">上班开场<br>2 min</div><div class="aa">把「今天 3 件事」摆到键盘边</div><div class="bb">这是全天唯一的工作方法改动，不引入复杂工具</div>
      <div class="hh">午休后<br><span class="badge p0">核心锚点</span></div><div class="aa">下楼走 10 分钟，不换衣服、不计配速</div><div class="bb"><b>故意放在午休而不是下班后</b>：下班后健身的失败率最高，午休时人还在「启动状态」里</div>
      <div class="hh">进家门<br>第 1 动作</div><div class="aa">手机放进固定盒子 / 抽屉充电</div><div class="bb">物理隔离 &gt; 意志力；充电器不进卧室</div>
      <div class="hh">21:30<br>15 min</div><div class="aa">「黄金块」：读书 2 页 / 1 组居家动作 / 1 段技能，三选一</div><div class="bb"><b>做完就停</b>，允许只做 2 分钟；状态好也不追加（防透支）</div>
      <div class="hh">22:30<br>1 min</div><div class="aa">写 1 句日志 + 打 1 个勾</div><div class="bb">只记录不评判；这是反馈回路的闭合点</div>
      <div class="hh">23:30</div><div class="aa">手机不上床，0:30 前睡</div><div class="bb">睡不好会让第二天所有任务的启动成本翻倍</div>
    </div>
    <div class="note acc"><b>一天真正的考核只有一项：</b>22:30 那一格勾。其他全部是「做了更好，没做不算输」。</div>
  </div>

  <div class="card">
    <h3>三档弹性（防放弃的核心装置）</h3>
    <p class="hint">同一个任务永远有三档。选哪一档由当天状态决定，<b>不是由意志力决定</b>。</p>
    <div class="lvl">
      <div class="lvlcard low"><div class="lh">🟠 保底档 <span class="badge p1">算完成</span></div><div class="small" style="margin-bottom:6px">触发：加班 / 情绪差 / 生病 / 就是不想动</div><div style="font-size:13px">下楼走 5 分钟 <b>或</b> 读 1 页 <b>或</b> 只打 1 个勾<br>（三选一，≤2 分钟）</div><div class="small" style="margin-top:8px;color:#b45a22"><b>保底档也算完成，也给奖励。</b>否则它形同虚设。</div></div>
      <div class="lvlcard std"><div class="lh">🔵 标准档</div><div class="small" style="margin-bottom:6px">触发：正常工作日</div><div style="font-size:13px">午休走 10 分钟 + 21:30 的 15 分钟块 + 打勾</div><div class="small" style="margin-top:8px">这是设计基准，不追求天天做到。</div></div>
      <div class="lvlcard plus"><div class="lh">🟢 加餐档</div><div class="small" style="margin-bottom:6px">触发：状态好、有余电</div><div style="font-size:13px">额外 +20 分钟运动 / 阅读 / 学习</div><div class="small" style="margin-top:8px"><b>不计入考核</b>，也不用来「补」之前欠的。</div></div>
    </div>
  </div>

  <div class="grid2">
    <div class="card">
      <h3>2 分钟起步动作库</h3>
      <p class="hint">卡住时不要想「今天要不要健身 / 看书」，只想下面这一个物理动作。</p>
      <table class="tbl">
        <thead><tr><th>想做的事</th><th>只做这个</th></tr></thead>
        <tbody>
          <tr><td>运动</td><td>穿上鞋、站到门口</td></tr>
          <tr><td>读书</td><td>把书翻开，放在桌上</td></tr>
          <tr><td>学习 / 做工具</td><td>打开编辑器，新建一个空文件</td></tr>
          <tr><td>力量训练</td><td>把垫子铺开，做 1 个深蹲</td></tr>
          <tr><td>出门 / 不躺平</td><td>拿钥匙、开门、走到电梯口</td></tr>
          <tr><td>复盘</td><td>打开本页，写 4 个字</td></tr>
        </tbody>
      </table>
      <div class="note" style="margin-bottom:0">原理：动作一旦发生， continuation 的概率远高于「从零启动」。第一下不需要动机，只需要足够小。</div>
    </div>
    <div class="card">
      <h3>if–then 执行意图（预先写死）</h3>
      <p class="hint">临场做决定最耗电。提前把 6 种高失败场景的决定写好，发生时直接照做。</p>
      <table class="tbl">
        <thead><tr><th>如果…</th><th>就…</th></tr></thead>
        <tbody>
          <tr><td>加班到家很晚</td><td>不补计划，直接保底档 + 打勾，洗澡睡觉</td></tr>
          <tr><td>下雨 / 天冷</td><td>改在楼道或屋内走 5 分钟，仍算完成</td></tr>
          <tr><td>心里烦、什么都不想做</td><td>只做「把手机放进盒子」这一个动作，其余全部免</td></tr>
          <tr><td>手又伸向手机</td><td>先起身喝一杯水，再决定要不要拿</td></tr>
          <tr><td>周六 10 点还没出门</td><td>不换衣服，直接下楼买一瓶水就回来（算赢）</td></tr>
          <tr><td>连着 3 天没打勾</td><td>启动「3 天重启协议」，不补、不罚、不反省</td></tr>
        </tbody>
      </table>
    </div>
  </div>
</section>

<!-- ============ 06 每周执行计划 ============ -->
<section id="weekly" v-show="inGroup('start', 'daily', 'weekly')">
  <div class="sec-head"><span class="sec-no">06 / WEEKLY</span><h2>每周执行计划</h2><div class="desc">7 个锚点，每周最多改 1 个变量</div></div>
  <div class="card">
    <table class="tbl">
      <thead><tr><th style="width:80px">日</th><th>本周锚点</th><th>最低版本</th><th style="width:120px">优先级</th></tr></thead>
      <tbody>
        <tr><td>周一</td><td>花 5 分钟写下本周 3 件事（贴墙上）</td><td>只写 1 件也算</td><td><span class="badge p0">P0</span></td></tr>
        <tr><td>周二</td><td>居家力量 15 分钟（深蹲 / 俯卧撑 / 平板，各 3 组）</td><td>1 个深蹲</td><td><span class="badge p1">P1 · M2 起</span></td></tr>
        <tr><td>周三</td><td>社交最小动作：给 1 个人发条消息，或午饭不独自吃</td><td>和店员 / 同事正常说 30 秒话</td><td><span class="badge p1">P1</span></td></tr>
        <tr><td>周四</td><td>居家力量 15 分钟 或 快走 30 分钟</td><td>下楼 5 分钟</td><td><span class="badge p1">P1 · M2 起</span></td></tr>
        <tr><td>周五</td><td>本周产出物推进 20 分钟（M2 起）</td><td>打开文件夹看一眼</td><td><span class="badge p2">P2 · M2 起</span></td></tr>
        <tr><td>周六</td><td><b>半天出门</b>：离开家 ≥ 3 小时（公园 / 图书馆 / 菜市场 / 徒步 / 邻市）</td><td>10 点前出一次门</td><td><span class="badge p0">P0</span></td></tr>
        <tr><td>周日</td><td>10 分钟周复盘 + 定下周 1 件事 + 结算周奖励</td><td>只打 1 个勾</td><td><span class="badge p0">P0</span></td></tr>
        <tr><td>每天</td><td>22:30 打 1 个勾（保底 / 标准 / 加餐三态）</td><td>保底档</td><td><span class="badge p0">P0</span></td></tr>
      </tbody>
    </table>
    <div class="grid2" style="margin-top:16px">
      <div class="note acc" style="margin:0"><b>周末防躺平协议：</b>不要求「充实的周末」，只要求「周六 10 点前跨出家门一次」。躺平最大的敌人不是懒，是没跨出那道门。跨出去之后做什么都不重要，回家也不算违约。</div>
      <div class="note" style="margin:0"><b>每周人情世故微练习：</b>主动与 1 个不熟的人产生一次正常交流（店员、保安、同事、邻居），并在周复盘里写 1 句客观观察。阅历不是玄学，是「接触样本量」；这条把样本量变成可计数的动作。</div>
    </div>
  </div>
</section>

<!-- ============ 07 能力建设 ============ -->
<section id="build" v-show="inGroup('build')">
  <div class="sec-head"><span class="sec-no">07 / BUILD</span><h2>学习 · 健身 · 专业能力</h2><div class="desc">三条线各自从 0 起步，互不捆绑</div></div>
  <div class="grid3">
    <div class="card" style="margin:0">
      <h3>🏃 健身 <span class="badge p0">P0 先通电</span></h3>
      <p class="hint">目标是恢复体能与精力，不是体型。65kg / 1.68m 属正常区间，别给自己加身材焦虑。</p>
      <table class="tbl">
        <thead><tr><th>周次</th><th>内容</th></tr></thead>
        <tbody>
          <tr><td>W1–W4</td><td>每天快走 10–20 分钟，无强度要求，不换运动服也算</td></tr>
          <tr><td>W5–W12</td><td>快走/慢跑 30 分钟 ×3 次/周 + 居家力量 15 分钟 ×2 次/周</td></tr>
          <tr><td>M4 起</td><td>力量进阶：深蹲 / 俯卧撑 / 平板支撑，每组次数每周 +1</td></tr>
        </tbody>
      </table>
      <h4>可测指标（月更）</h4>
      <div class="small">连续快走时长 · 俯卧撑连续个数 · 静息心率 · 腰围 · 体重（每周固定同一时间称 1 次）</div>
      <h4>饮食：只改 1 条</h4>
      <div class="note acc" style="margin-bottom:0">不节食、不叠加。从这两条里<b>只选一条</b>执行 4 周：① 晚上不喝含糖饮料；② 22:00 后不吃正餐。做到一条就够，第二条下个月再说。</div>
    </div>
    <div class="card" style="margin:0">
      <h3>📖 学习 <span class="badge p0">P0 修通道</span></h3>
      <p class="hint">「看不进书」是注意力被 15 秒反馈驯化，不是记忆力退化。用脱敏式重训，不靠硬扛。</p>
      <table class="tbl">
        <thead><tr><th>要点</th><th>做法</th></tr></thead>
        <tbody>
          <tr><td>尺寸</td><td>2 页起步，读完就允许合上</td></tr>
          <tr><td>计时</td><td>10 分钟定时器（不用 25 分钟番茄）</td></tr>
          <tr><td>介质</td><td>纸质书，手机留在另一个房间</td></tr>
          <tr><td>输出</td><td>写 1 句「读到什么」，不写感想、不写评价</td></tr>
          <tr><td>频次</td><td>放进 21:30 黄金块，与运动三选一</td></tr>
        </tbody>
      </table>
      <h4>选书规则（比书单更重要）</h4>
      <ul class="tight">
        <li>≤ 200 页、想读、能 10 分钟读完一小节</li>
        <li><b>不选</b>专业书、大部头、「应该读」的书</li>
        <li>方向示例：《原子习惯》（薄、直接讲习惯系统）、《被讨厌的勇气》（对话体、关自信）、任意一本 150 页内的随笔或游记</li>
        <li>第 1 本必须在 3 天内开始，选不出来就随手拿一本最薄的</li>
      </ul>
      <div class="note" style="margin-bottom:0">M1 目标只是「读完 1 本薄书」。读完这件事本身的反馈价值，远大于书的内容。</div>
    </div>
    <div class="card" style="margin:0">
      <h3>🛠 专业能力 <span class="badge p1">P1 · M2 起</span></h3>
      <p class="hint">不「系统学习」，只做「工作里马上能用的一件小工具」。学完立刻用上，避免再次出现「学了没用」的挫败。</p>
      <h4>4 个候选（选 1 个，别多选）</h4>
      <ul class="tight">
        <li>用脚本把每周都要做的报表 / 取数自动化，30 分钟 → 3 分钟</li>
        <li>把自己负责的系统画成一张拓扑图 + 一页运维说明</li>
        <li>整理一份常见故障处置清单，成为团队里能被引用的那份文档</li>
        <li>写一个小工具解决自己每天都要手动点 5 次的操作</li>
      </ul>
      <h4>节奏与产出</h4>
      <div class="small">每 6–8 周 1 个可展示物 → 直接可写进简历；12 个月内累计 2–3 个。<b>证书类只报 1 个，且 M6 之后再决定</b>，不要用它替代动手。</div>
      <div class="note ok" style="margin-bottom:0"><b>这是「追上同龄人」最实的一条：</b>8 年信息化经验很多人有，但多数没有作品。把隐性经验显性化，比再学一门新课的回报高得多。</div>
    </div>
  </div>
</section>

<!-- ============ 08 社会阅历与旅行 ============ -->
<section id="social" v-show="inGroup('social')">
  <div class="sec-head"><span class="sec-no">08 / EXPOSURE</span><h2>社会阅历与旅行任务</h2><div class="desc">阅历 = 样本量，可以计数</div></div>
  <div class="grid2">
    <div class="card">
      <h3>L0 → L3 阶梯</h3>
      <p class="hint">每一级都有明确的「算完成」条件。不靠「多出去走走」这种无法验收的话。</p>
      <table class="tbl">
        <thead><tr><th>级别</th><th>时间</th><th>任务与算完成条件</th></tr></thead>
        <tbody>
          <tr><td><span class="badge p0">L0</span></td><td>M1</td><td>每周 1 次与不熟的人正常交流 ≥30 秒；独自去 1 家没进过的店吃饭。<b>各计 1 次</b></td></tr>
          <tr><td><span class="badge p1">L1</span></td><td>M1–M3</td><td>市内 1 次独自半日行程（自己规划交通与吃饭）；参加 1 次线下活动，坐满 30 分钟即算</td></tr>
          <tr><td><span class="badge p1">L2</span></td><td>M4–M6</td><td><b>出省 1 次</b>：2–3 天，独自完成订票 / 订房 / 行程，并现场处理 1 个意外（改签、找路、换店都算）</td></tr>
          <tr><td><span class="badge b-green">L3</span></td><td>M7–M12</td><td>出省累计 ≥ 2 次，其中 1 次为「从没做过的类型」（爬山 / 看海 / 独自长途 / 古城）；主动组织 1 次 2–3 人小聚</td></tr>
        </tbody>
      </table>
      <h4>每次出行强制 3 件产出（缺一不算完成）</h4>
      <ul class="tight">
        <li>1 张自己拍的照片</li>
        <li>1 条「遇到的人 / 事」的客观记录（不写感想）</li>
        <li>1 句「下次改进」</li>
      </ul>
      <div class="note" style="margin-bottom:0">这 3 条就是人情世故的刻意练习：观察别人怎么处理事、自己哪里卡住，比读十本「社交技巧」有用。</div>
    </div>
    <div class="card">
      <h3>第一次出省 · 最小可行方案模板</h3>
      <p class="hint">照抄即可，目的是把「想了很久没走」变成 3 天内可下单的具体动作。</p>
      <table class="tbl">
        <thead><tr><th>项</th><th>约束（务实、家境一般）</th></tr></thead>
        <tbody>
          <tr><td>目的地</td><td>邻省、高铁 ≤ 3 小时，不选网红远途</td></tr>
          <tr><td>时长</td><td>2 天 1 夜，周五晚或周六早出发</td></tr>
          <tr><td>行程</td><td>只定 3 个必去点，其余留白；不排满</td></tr>
          <tr><td>预算</td><td>交通 300–500 / 住宿 200–300 / 餐饮 200 / 门票与机动 200，<b>总 1000–1500 元</b>，超预算不升级目的地</td></tr>
          <tr><td>出发前 3 天</td><td>D-3 订票订房 → D-2 存 3 个地点到地图 → D-1 收好身份证 / 充电宝 / 一双好走的鞋</td></tr>
          <tr><td>兜底</td><td>临行前不想去：允许改期一次，但必须当场定下新日期，不允许「再说」</td></tr>
        </tbody>
      </table>
      <h4>关于「未婚 / 无对象」</h4>
      <div class="note warn" style="margin-bottom:0">不设脱单 KPI、不列相亲次数、不把社交变成任务考核。只做两件可控事：<b>扩大线下样本</b>（L0–L3）与<b>恢复状态</b>（能量 / 自信）。把它写成硬指标，等于给自己再造一个必败项。</div>
    </div>
  </div>
</section>

<!-- ============ 09 检查方案 ============ -->
<section id="check" v-show="inGroup('dashboard', 'check', 'tracking')">
  <div class="sec-head"><span class="sec-no">09 / CHECK</span><h2>检查方案</h2><div class="desc">检查 ≠ 考核，是给反馈回路提供数据</div></div>
  <div class="grid2">
    <div class="card">
      <h3>A · 身体基线检查</h3>
      <p class="hint">32 岁、久坐、8 年体重上升、无运动习惯。建议做一次基础体检，目的不是找病，是<b>拿到 12 个月后可对比的数字</b>。</p>
      <table class="tbl">
        <thead><tr><th>项目</th><th>为什么测</th><th>基线</th><th>M12 复测</th></tr></thead>
        <tbody id="examRows"></tbody>
      </table>
      <div class="small" style="margin-top:8px">表格可直接填写；数据仅存本机。若已有近期体检报告，直接抄进来即可。</div>
      <div class="note" style="margin-bottom:0">不制造恐慌：这些是常规项目。真正要盯的长期指标是「静息心率下降、连续运动时长上升、腰围下降」，体重只是其中之一。</div>
    </div>
    <div class="card">
      <h3>B · 方案健康检查</h3>
      <table class="tbl">
        <thead><tr><th>频率</th><th>检查内容</th><th>耗时</th></tr></thead>
        <tbody>
          <tr><td>周检（周日）</td><td>5 问：本周打勾 x/7？保底档用了几次？手机日均时长？有没有出过门？0:30 前睡了几天？</td><td>10 min</td></tr>
          <tr><td>月检（月末）</td><td>六维重新打分 → 更新雷达与趋势图；指标前后对比；下月只改 1 个变量</td><td>20 min</td></tr>
          <tr><td>季检（M3/M6/M9）</td><td>阶段验收；<b>允许把目标下调一档，但不允许取消条目</b></td><td>30 min</td></tr>
          <tr><td>年检（M12）</td><td>列出 5 件新东西 → 完整年度复盘 → 定下一年</td><td>60 min</td></tr>
        </tbody>
      </table>
      <h4>红线预警表（触发即降档，不硬扛）</h4>
      <table class="tbl">
        <thead><tr><th>触发条件</th><th>自动动作</th></tr></thead>
        <tbody>
          <tr><td>连续 3 天 0 勾</td><td>启动「3 天重启协议」，只保留 1 件事 ×3 天</td></tr>
          <tr><td>连续 2 周日均手机 &gt; 6h</td><td>不加强管控，改为把手机隔离点前移到「进小区门」</td></tr>
          <tr><td>连续 2 周保底档占比 &gt; 80%</td><td>说明标准档定太高 → 把黄金块从 15 分钟降到 5 分钟</td></tr>
          <tr><td>月检六维有 2 维不升反降</td><td>本月下调该维度目标，不新增任何任务</td></tr>
          <tr><td>情绪持续低落 ≥ 2 周、影响睡眠与进食</td><td>暂停全部指标，优先休息；<b>建议寻求专业心理 / 医疗帮助</b></td></tr>
        </tbody>
      </table>
      <div class="note warn" style="margin-bottom:0">最后一条不是计划失败，是正确判断。一份人生规划不该替代专业帮助；该求援时求援，本身就是执行力。</div>
    </div>
  </div>
</section>

<!-- ============ 10 复盘表 ============ -->
<section id="review" v-show="inGroup('review')">
  <div class="sec-head"><span class="sec-no">10 / REVIEW</span><h2>复盘表</h2><div class="desc">可直接填写、自动保存 · 只记录不评判</div></div>
  <div class="card">
    <div class="note acc"><b>唯一规则：复盘里禁止形容词。</b>不写「又废了一天 / 我很差 / 状态不好」，只写事实与触发条件。把复盘当成调试日志，不是自责现场 —— 对一个自信已经被消耗过的人，这一点比复盘本身更重要。</div>
    <table class="tbl">
      <thead><tr><th>禁止（评判）</th><th>改成（事实）</th></tr></thead>
      <tbody>
        <tr><td>「我又没做到，真没用」</td><td>「周三、周四 0 勾；触发：连续两天加班到 22:00」</td></tr>
        <tr><td>「这周状态很差」</td><td>「本周 3/7 勾，其中保底 2 次；手机日均 5.5h」</td></tr>
        <tr><td>「我根本坚持不了」</td><td>「第 2 周中断 3 天；下周把黄金块从 15 分钟改为 5 分钟」</td></tr>
      </tbody>
    </table>
  </div>
  <div class="card">
    <h3>日复盘 · 一行四格 <span class="badge p0">每天 1 分钟</span></h3>
    <p class="hint">写一周即可（7 行）。真实用法是每天 22:30 填一行，别一次补一周。</p>
    <table class="tbl">
      <thead><tr><th style="width:80px">日期</th><th>今天做了哪 1 件事</th><th style="width:90px">档位</th><th style="width:100px">手机时长</th><th>1 句客观记录</th></tr></thead>
      <tbody id="dailyReviewRows"></tbody>
    </table>
  </div>
  <div class="grid2">
    <div class="card">
      <h3>周复盘模板 <span class="badge p0">周日 10 分钟</span></h3>
      <div class="kv"><span>本周打勾</span><div class="editable" data-note="w1" data-ph="x / 7" style="min-width:120px"></div></div>
      <div class="kv"><span>最有感的 1 件事（事实）</span><div class="editable" data-note="w2" data-ph="写一件事，不写感受" style="min-width:120px"></div></div>
      <div class="kv"><span>卡住的地方 / 触发条件</span><div class="editable" data-note="w3" data-ph="加班？太晚？手机？" style="min-width:120px"></div></div>
      <div class="kv"><span>下周只改 1 个变量</span><div class="editable" data-note="w4" data-ph="只写 1 条" style="min-width:120px"></div></div>
      <div class="kv"><span>周奖励是否兑现</span><div class="editable" data-note="w5" data-ph="已兑现 / 未兑现 + 原因" style="min-width:120px"></div></div>
      <div class="kv"><span>本周唯一差异点</span><div class="editable" data-note="w6" data-ph="一个和上周不一样的地方" style="min-width:120px"></div></div>
    </div>
    <div class="card">
      <h3>月复盘模板 <span class="badge p1">月末 20 分钟</span></h3>
      <div class="kv"><span>六维均分（前 → 后）</span><div class="editable" data-note="m1" data-ph="如 32 → 41" style="min-width:120px"></div></div>
      <div class="kv"><span>体重 / 腰围 / 静息心率</span><div class="editable" data-note="m2" data-ph="填入数字" style="min-width:120px"></div></div>
      <div class="kv"><span>本月读完 / 产出物 / 出行</span><div class="editable" data-note="m3" data-ph="本数 / 名称 / 次数" style="min-width:120px"></div></div>
      <div class="kv"><span>保底档用了几次</span><div class="editable" data-note="m4" data-ph="次数" style="min-width:120px"></div></div>
      <div class="kv"><span>下月只改 1 个变量</span><div class="editable" data-note="m5" data-ph="只写 1 条" style="min-width:120px"></div></div>
      <div class="kv"><span>目标是否需要下调</span><div class="editable" data-note="m6" data-ph="允许下调，不允许取消" style="min-width:120px"></div></div>
      <div class="small" style="margin-top:10px">月复盘的「综合分」与「体重」可在「进度追踪」里录入，会自动画进趋势图。</div>
    </div>
  </div>
</section>

<!-- ============ 11 奖励制度 ============ -->
<section id="reward" v-show="inGroup('reward', 'safety')">
  <div class="sec-head"><span class="sec-no">11 / REWARD</span><h2>奖励制度</h2><div class="desc">修反馈回路，不喂回成瘾</div></div>
  <div class="grid2">
    <div class="card">
      <h3>四层奖励（成本可控、不与目标冲突）</h3>
      <table class="tbl">
        <thead><tr><th>层级</th><th>触发条件</th><th>奖励（提前写死）</th><th>预算</th></tr></thead>
        <tbody>
          <tr><td><span class="badge p0">即时 · 每日</span></td><td>打完当天那一格勾</td><td>一杯好咖啡 / 1 集固定剧 / 10 分钟游戏（<b>三选一，有上限、有时长</b>）</td><td>≈10 元</td></tr>
          <tr><td><span class="badge p1">周奖</span></td><td>本周打勾 ≥ 5 天（保底档计入）</td><td>下馆子一顿 / 一场电影 / 一件小东西</td><td>≤100 元</td></tr>
          <tr><td><span class="badge p1">月奖</span></td><td>月检完成 + 指标未清零</td><td>半天出行 / 一双跑鞋 / 一本想买的书</td><td>≤300 元</td></tr>
          <tr><td><span class="badge b-green">季奖</span></td><td>阶段验收通过</td><td><b>把那次出省旅行本身设为季奖</b>（一举两得，同时完成阅历任务）</td><td>1000–1500 元</td></tr>
        </tbody>
      </table>
      <div class="note ok" style="margin-bottom:0"><b>为什么季奖用旅行：</b>它同时是奖励、阅历样本、记忆差异点，一份预算买到三种回报。别再单独花钱买「犒赏」。</div>
    </div>
    <div class="card">
      <h3>白名单 / 黑名单 / 四条铁律</h3>
      <table class="tbl">
        <thead><tr><th>✅ 白名单</th><th>🚫 黑名单</th></tr></thead>
        <tbody><tr><td>有明确终点的：1 集、1 杯、1 顿、1 次半天出行、实物小件</td><td>无终点的：无限刷短视频、通宵游戏、「今天随便放松一下」、报复性熬夜</td></tr></tbody>
      </table>
      <h4>四条铁律</h4>
      <ul class="tight">
        <li><b>不预支：</b>先打勾后兑现，不「今天先爽明天补」。</li>
        <li><b>不追罚、不追扣：</b>断签不扣掉已得的奖励，也不要求补回来。</li>
        <li><b>保底档也给奖励：</b>否则「保底算完成」就是一句空话，人会直接放弃整个系统。</li>
        <li><b>清单提前写死：</b>临场决定奖励，几乎必然退化成刷手机。</li>
      </ul>
      <div class="note warn" style="margin-bottom:0"><b>明确不设惩罚。</b>低执行力人群对惩罚极敏感，一旦系统里带罚则，第一反应是逃离整个系统，而不是改行为。这里只有「降档」，没有「处罚」。</div>
    </div>
  </div>
</section>

<!-- ============ 12 防放弃机制 ============ -->
<section id="safety" v-show="inGroup('reward', 'safety')">
  <div class="sec-head"><span class="sec-no">12 / ANTI-QUIT</span><h2>防放弃机制</h2><div class="desc">为「低执行力 + 自信被消耗」专门设计</div></div>
  <div class="card">
    <p class="hint">这一区不是补充，是整套方案的地基。10 条机制，每条都写清「为什么」和「怎么做」。</p>
    <div class="sysgrid" id="safetyGrid"></div>
  </div>
  <div class="grid2">
    <div class="card">
      <h3>3 天重启协议</h3>
      <p class="hint">断签后最常见的是「补回来 → 补不动 → 彻底放弃」。协议把这条路直接掐掉。</p>
      <div style="display:grid;gap:8px">
        <div class="lvlcard low"><b>D+1 发现断签</b><div class="small">不补、不罚、不反省、不写长篇总结。承认「断了」这一事实即可。</div></div>
        <div style="text-align:center;color:var(--mute);font-size:12px">↓</div>
        <div class="lvlcard std"><b>D+1 起，目标降到「只做 1 件事」× 3 天</b><div class="small">从 3 件事里挑最容易的 1 件（通常是「打 1 个勾」），连续 3 天保底档。</div></div>
        <div style="text-align:center;color:var(--mute);font-size:12px">↓</div>
        <div class="lvlcard plus"><b>3 天后自动回到标准档</b><div class="small">不重新制定计划、不「这次一定」，只是安静地回到原来的锚点。</div></div>
      </div>
    </div>
    <div class="card">
      <h3>系统真正的成败标准</h3>
      <div class="note acc" style="font-size:14px"><b>不是「12 个月全做到」，而是「12 个月后你还在系统里」。</b></div>
      <p>允许发生的事：断签、降档、目标下调、某个月几乎空白、旅行改期、读书读不下去换一本。</p>
      <p>不允许发生的只有一件：<b>把整个页面关掉，再也不打开</b>。</p>
      <h4>为什么这套更可能成</h4>
      <ul class="tight">
        <li>考核对象是「打勾次数」这种累计量，不是「连续天数」这种一断就归零的量</li>
        <li>每个任务都有 2 分钟版本，最差的日子也能交付一个勾</li>
        <li>环境替你做了大部分决定（鞋在门口、手机在盒里、if-then 已写死）</li>
        <li>反馈即时可见：热力图、雷达、趋势图，都是给「耐心和自信」回血用的</li>
        <li>没有惩罚、没有宏大叙事、不要求先「振作起来」</li>
      </ul>
      <div class="note ok" style="margin-bottom:0">你不是要证明自己能坚持 365 天。你只需要把今天那一格点亮，然后明天还愿意打开这一页。</div>
    </div>
  </div>
</section>

<!-- ============ 13 进度追踪 ============ -->
<section id="tracking" v-show="inGroup('dashboard', 'check', 'tracking')">
  <div class="sec-head"><span class="sec-no">13 / TRACKING</span><h2>进度追踪</h2><div class="desc">所有勾选与填写自动保存至个人空间数据库</div></div>

  <div class="card">
    <h3>第一季打卡热力图 · 12 周 × 7 天 = 84 格 <span class="badge p0">核心反馈装置</span></h3>
    <p class="hint">点击格子循环切换：<b>空 → 保底 → 标准 → 加餐 → 空</b>。保底也算完成。<span id="saveflag" class="saveflag" style="margin-left:8px">✓ 已保存</span></p>
    <div class="heat-labels"><span>一</span><span>二</span><span>三</span><span>四</span><span>五</span><span>六</span><span>日</span></div>
    <div id="heatmap"></div>
    <div class="heat-legend">
      <span><i style="background:#eef2f5;border:1px solid #e6ebef"></i>空</span>
      <span><i style="background:#f6d3b6"></i>保底档</span>
      <span><i style="background:#2f5d8c"></i>标准档</span>
      <span><i style="background:#2f8f6b"></i>加餐档</span>
      <span style="margin-left:auto;color:var(--mute)">点击切换 · 支持鼠标拖选</span>
    </div>
    <div class="grid4" style="margin-top:14px" id="heatStats"></div>
    <div class="note" style="margin-bottom:0">别追求全蓝全绿。一张有橙色保底、有空白、但整体不断的热力图，比一张完美 7 天就停掉的热力图有用 10 倍。</div>
  </div>

  <div class="grid2">
    <div class="card">
      <h3>六维评分（拖动即更新雷达）</h3>
      <p class="hint">月末复测一次即可，别天天改。</p>
      <div id="scoreSliders"></div>
      <div class="small" style="margin-top:10px">蓝色虚线为 12 月目标：活力75 / 心力75 / 执行80 / 自信75 / 专业80 / 阅历70。</div>
    </div>
    <div class="card">
      <h3>关键指标录入</h3>
      <p class="hint">改动会同步到顶部看板与趋势图。</p>
      <div id="metricInputs"></div>
      <h4>月度数据录入（画趋势图）</h4>
      <div style="display:flex;gap:7px;flex-wrap:wrap;align-items:center">
        <select id="mMonth" style="font-size:12.5px"></select>
        <span class="small">综合分</span><input type="number" id="mScore" min="0" max="100" value="40" style="width:70px">
        <span class="small">体重 kg</span><input type="number" id="mWeight" min="40" max="120" step="0.5" value="64" style="width:74px">
        <button class="btn pri" id="mSave">记录该月</button>
      </div>
      <div id="mTable" style="margin-top:10px"></div>
    </div>
  </div>

  <div class="grid2">
    <div class="chartbox"><div class="t">综合分趋势</div><div class="s">蓝虚线＝计划轨迹　橙实线＝实际录入</div><div id="chartScore"></div></div>
    <div class="chartbox"><div class="t">体重趋势（kg）</div><div class="s">蓝虚线＝计划轨迹（65 → 61）　橙实线＝实际录入</div><div id="chartWeight"></div></div>
  </div>

  <div class="card">
    <h3>阶段任务清单 <span class="badge p1">驱动总览看板的阶段进度</span></h3>
    <p class="hint">勾选状态自动保存；每个阶段完成率会回写到看板。</p>
    <div class="grid3" id="taskGroups"></div>
  </div>

  <div class="card">
    <h3>数据管理</h3>
    <div class="btnrow">
      <button class="btn pri" id="btnExport">导出进度 JSON（备份）</button>
      <button class="btn" id="btnImport">导入备份</button>
      <button class="btn" id="btnPrint">打印 / 存为 PDF</button>
      <button class="btn danger" id="btnReset">清空全部数据</button>
      <input type="file" id="fileInput" accept=".json" style="display:none">
      <span class="small">数据实时保存至个人空间数据库；建议定期导出 JSON 备份。</span>
    </div>
  </div>
</section>

<footer v-show="!embedded">
  <div>REBOOT / 2026 · 云端版　|　所有记录保存至个人空间数据库，仅本人可见。</div>
  <div>今天是剩下日子里最年轻的一天 —— 但这句话只有配上「一格勾」才成立。</div>
</footer>

</main>
</div>

    <div v-show="!embedded" class="rb-account">
      <span class="rb-dot" aria-hidden="true"></span>
      <span id="currentUser">{{ accountName }}</span>
      <button type="button" id="btnChangePassword" @click="changePassword">修改密码</button>
      <button type="button" id="btnLogout" @click="logout">退出</button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { ssoConfig } from '@/config'
import {
  fetchRestartState,
  saveRestartState,
  resetRestartState,
  type RestartState,
} from '@/api/restart'
import {
  getRebootPlanState,
  initRebootPlan,
  syncRebootPlanState,
} from './reboot-plan'
import '@/styles/reboot.css'

const props = withDefaults(
  defineProps<{
    embedded?: boolean
    activeGroup?: string
  }>(),
  { embedded: false, activeGroup: 'overview' },
)
const emit = defineEmits<{
  loaded: [state: RestartState]
  saved: [state: RestartState]
  loadError: []
}>()

const auth = useAuthStore()
const rootEl = ref<HTMLElement | null>(null)
let cleanup: (() => void) | undefined
let destroyed = false

const accountName = computed(
  () => auth.user?.name || auth.user?.preferred_username || auth.user?.sub || '已登录用户',
)

function inGroup(...groups: string[]): boolean {
  return !props.embedded || groups.includes(props.activeGroup)
}

function changePassword() {
  window.location.assign(`${ssoConfig.issuer}/account/password`)
}

function logout() {
  const issuer = ssoConfig.issuer
  const hint = auth.idToken ? `&id_token_hint=${encodeURIComponent(auth.idToken)}` : ''
  auth.clear()
  window.location.assign(
    `${issuer}/connect/logout?post_logout_redirect_uri=${encodeURIComponent(issuer + '/')}${hint}`,
  )
}

function syncState(state: RestartState): void {
  if (rootEl.value) syncRebootPlanState(rootEl.value, state)
}

function getState(): RestartState | null {
  return rootEl.value ? getRebootPlanState(rootEl.value) : null
}

defineExpose({ syncState, getState })

onMounted(async () => {
  if (!rootEl.value) return
  const root = rootEl.value
  try {
    const res = await fetchRestartState()
    if (destroyed) return
    cleanup = initRebootPlan(root, {
      state: res.state,
      scoring: res.scoring,
      embedded: props.embedded,
      persist: (state: RestartState) => saveRestartState(state),
      reset: () => resetRestartState(),
      onSaved: (state: RestartState) => emit('saved', state),
    })
    const state = getRebootPlanState(root)
    if (state) emit('loaded', state)
  } catch (err) {
    emit('loadError')
    ElMessage.error('计划数据加载失败，请检查服务状态后刷新重试')
    console.error('[restart] load failed', err)
  }
})

onUnmounted(() => {
  destroyed = true
  cleanup?.()
})
</script>
