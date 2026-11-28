'use strict';
const addonPages = {
  taxonomy: ['栏目管理','结构与影响', categoryInspector],
  articles: ['稿件列表','稿件模板', templateDesk],
  review: ['审核任务','分配与期限', assignmentDesk],
  release: ['发布操作','排期日历', scheduleDesk],
  topics: ['专题管理','专题预览与排序', curationDesk],
  admin: ['人员角色','日志检索与导出', auditDesk]
};
const selectedTab = new Map();
const outlineFilter = {word:'',status:''};
const queueFilter = {word:'',status:'',mode:'',staff:'',page:1};
const auditFilter = {module:'',actor:'',action:'',target:'',from:'',to:'',page:1};
let currentMonth = new Date().toLocaleDateString('en-CA',{year:'numeric',month:'2-digit'}).replace(/\/|,/g,'-');
if (!/^\d{4}-\d{2}$/.test(currentMonth)) currentMonth = localYmd(new Date()).slice(0,7);
let selectedDay = '';
let calendarMode = 'month';
let inspectedCategory = null;
let curationTopic = null;
let curationOrder = null;
let auditMode = 'logs';
let revisionPanel = null;

for (const [key,[baseLabel,extraLabel,work]] of Object.entries(addonPages)) {
  const initial = screens[key];
  screens[key] = async () => {
    const tab = selectedTab.get(key) || 'base';
    const content = await (tab === 'base' ? initial() : work());
    return '<div class="screen-tabs" role="group" aria-label="工作视图">' +
      toggleButton(baseLabel,tab === 'base',() => {selectedTab.set(key,'base'); return refresh();}) +
      toggleButton(extraLabel,tab === 'extra',() => {selectedTab.set(key,'extra'); return refresh();}) + '</div>' + content;
  };
}

function toggleButton(text,selected,handler) {
  return button(text,handler,selected ? 'tiny tab selected' : 'tiny tab');
}
function splitPanels(main, aside) {
  return '<div class="workflow-split"><div>' + main + '</div><div>' + aside + '</div></div>';
}
function labelNumber(items) {
  return '<div class="workflow-stat">' + items.map(([label,number]) => '<div><span>'+esc(label)+'</span><strong>'+esc(number)+'</strong></div>').join('') + '</div>';
}
function detailsPlaceholder(message) {
  return '<div class="empty">'+esc(message)+'</div>';
}
function pager(data, go) {
  const last = Math.max(1,Math.ceil(data.total / data.size));
  return '<div class="pagebar row"><span class="subtle">共 '+data.total+' 条 · '+data.page+' / '+last+'</span>' +
    button('上一页',() => go(data.page-1),'tiny',data.page <= 1) +
    button('下一页',() => go(data.page+1),'tiny',data.page >= last)+'</div>';
}
function namedInput(name,label,type,value,extra='') {
  return '<input name="'+name+'" type="'+type+'" aria-label="'+esc(label)+'" placeholder="'+esc(label)+'" value="'+esc(value)+'" '+extra+'>';
}
function namedSelect(name,label,opts) {
  return '<select name="'+name+'" aria-label="'+esc(label)+'">'+opts+'</select>';
}
function queryParams(source, ignored = []) {
  return new URLSearchParams(Object.entries(source).filter(([key,value]) => value !== '' && !ignored.includes(key))).toString();
}
function localYmd(day) {
  return day.getFullYear()+'-'+String(day.getMonth()+1).padStart(2,'0')+'-'+String(day.getDate()).padStart(2,'0');
}
function localToday() { return localYmd(new Date()); }
function limitMessage(title,message,info) {
  return '<div class="workflow-alert"><strong>'+esc(title)+'</strong><p>'+esc(message)+'</p>'+(info ? '<span>'+esc(info)+'</span>' : '')+'</div>';
}
function jump(page,tab) {
  if (tab) selectedTab.set(page,tab);
  if (active === page) return refresh();
  location.hash = page;
}
function safeDateInput(v) {
  return v ? String(v).slice(0,16) : '';
}
function byDate(items) {
  return items.reduce((days,event) => {
    const ymd = String(event.scheduled_at).slice(0,10);
    const events = days.get(ymd) || [];
    events.push(event);
    days.set(ymd,events);
    return days;
  },new Map());
}

async function categoryInspector() {
  const [outline,{aliases}] = await Promise.all([api('category-outline'),api('categories')]);
  const needle = outlineFilter.word.trim().toLowerCase();
  const aliasIds = new Set(aliases.filter((a) => a.alias_name.toLowerCase().includes(needle)).map((a) => a.category_id));
  const visible = outline.filter((a) => (!needle || a.path.toLowerCase().includes(needle) || aliasIds.has(a.id)) &&
    (!outlineFilter.status || String(a.enabled) === outlineFilter.status));
  const current = outline.find((c) => c.id === inspectedCategory);
  const impact = current ? await api('categories/'+current.id+'/impact') : null;
  const counts = labelNumber([['栏目总数',outline.length],['启用栏目',outline.filter((c) => c.enabled).length],
    ['二级及以下',outline.filter((c) => c.depth > 0).length],['维护别名',aliases.length]]);
  const filter = '<form id="outline-filter" class="filter">' +
    namedInput('word','搜索栏目路径或别名','search',outlineFilter.word,'maxlength="60"') +
    namedSelect('status','栏目状态',option('','全部状态',outlineFilter.status)+option('true','启用',outlineFilter.status)+option('false','停用',outlineFilter.status)) +
    '<button class="button secondary">搜索</button></form>';
  const outlineTable = table(['栏目结构','有效稿件','线上或排期','别名','操作'],visible.map((a) => [
    '<div class="tree-name" style="--depth:'+Math.min(a.depth,4)+'"><span>'+(a.depth ? '↳' : '◆')+'</span><strong>'+esc(a.name)+'</strong> '+onOff(a.enabled)+'</div>',
    a.article_count,a.online_count,a.alias_count,button('影响分析',() => {inspectedCategory = a.id; return refresh();})]));
  let aside = detailsPlaceholder('选择一个栏目查看所含稿件和变动影响。');
  if (impact) {
    const selected = impact.category;
    const aliases = impact.aliases.map((a) => '<span class="tag">'+esc(a.alias_name)+'</span>').join(' ');
    const restrictions = selected.online_count || impact.directChildren
      ? '迁移会保留稿件绑定。停用仍需检查启用子栏目、发布稿件与排期。'
      : '当前没有线上稿件或直属子栏目。删除仍受历史稿件和版本的外键约束。';
    aside = '<div class="context-body"><div class="context-title">'+esc(selected.path)+'</div>'+
      '<p class="subtle">'+esc(restrictions)+'</p>' +
      labelNumber([['直接子栏目',impact.directChildren],['当前稿件',selected.article_count]]) +
      '<h3>栏目别名</h3><div class="chips">'+(aliases || '暂无别名')+'</div>' +
      '<h3>最近更新稿件</h3>' + (impact.recentArticles.length ? '<ul class="data-list">'+impact.recentArticles.map((a) =>
        '<li><div><strong>'+esc(a.title)+'</strong><small>'+date(a.updated_at)+'</small></div>'+tag(a.status)+'</li>').join('')+'</ul>' : '<p class="subtle">暂无稿件</p>') +
      (is('taxonomy') ? button('移动栏目',() => moveCategory(selected,outline),'button secondary') : '') + '</div>';
  }
  return head('栏目结构与影响','查看栏目路径、别名与内容占用情况，调整归属时保留原有稿件引用。') + counts +
    splitPanels(panel('栏目树',filter+outlineTable),panel('变更影响',aside));
}
function moveCategory(category,outline) {
  const candidates = outline.filter((c) => c.id !== category.id && !descendsFrom(c,category.id,outline) &&
    (!category.enabled || c.enabled));
  form('移动栏目', '<p>当前路径　'+esc(category.path)+'</p>' +
    select('移动到', 'parentId', option('','根栏目',category.parent_id ?? '') +
      candidates.map((c) => option(c.id,c.path,category.parent_id ?? '')).join('')) +
    '<p class="subtle">栏目编号、已有稿件与别名均保留。</p>',
    (f) => api('categories/'+category.id+'/parent','PUT',{parentId:Number(f.get('parentId')) || null}), '移动');
}
function descendsFrom(category,parent,tree) {
  const ancestor = new Map(tree.map((node) => [node.id,node.parent_id]));
  const visited = new Set();
  let id = category.parent_id;
  while (id && !visited.has(id)) {
    if (id === parent) return true;
    visited.add(id);
    id = ancestor.get(id);
  }
  return false;
}

async function templateDesk() {
  if (!is('article')) return head('稿件模板','编辑可维护稿件模板。') + panel('模板库',detailsPlaceholder('当前角色没有稿件维护权限。'));
  const [templates,{categories}] = await Promise.all([api('templates'),api('categories')]);
  const enabled = categories.filter((c) => c.enabled);
  function edit(item) {
    const category = item?.category_id || '';
    form(item ? '修改稿件模板' : '创建稿件模板',
      input('模板名称','name',item?.name || '','text','maxlength="75" required') +
      input('使用场景','description',item?.description || '','text','maxlength="200" required') +
      input('建议标题','suggestedTitle',item?.suggested_title || '','text','maxlength="100" required') +
      select('默认栏目','categoryId',categoryOptions(categories,category,'由编辑选择')) +
      area('正文结构','body',item?.body || '','maxlength="4000" required') +
      select('模板状态','enabled',option('true','启用',item?.enabled ?? true)+option('false','停用',item?.enabled ?? true)),
      (f) => api(item ? 'templates/'+item.id : 'templates',item ? 'PUT':'POST',{
        name:f.get('name'),description:f.get('description'),suggestedTitle:f.get('suggestedTitle'),
        categoryId:Number(f.get('categoryId')) || null,body:f.get('body'),enabled:f.get('enabled') === 'true'}));
  }
  function use(item) {
    form('使用稿件模板',input('稿件标题','title',item.suggested_title,'text','maxlength="100" required') +
      select('所属栏目','categoryId',categoryOptions(enabled,item.category_id)) +
      '<h3>版式预览</h3><pre class="manuscript-text">'+esc(item.body)+'</pre>',
      async (f) => {
        await api('templates/'+item.id+'/draft','POST',{title:f.get('title'),categoryId:Number(f.get('categoryId'))});
        Object.assign(filters,{page:1,word:f.get('title'),status:'DRAFT',category:''});
        selectedTab.set('articles','base');
      },'生成草稿');
  }
  const cards = templates.map((t) => '<article class="template-card"><header><div><span class="subtle">'+
    esc(t.category_name || '通用模板')+'</span><h2>'+esc(t.name)+'</h2></div>'+onOff(t.enabled)+'</header><p>'+esc(t.description)+
    '</p><div class="template-sample"><strong>'+esc(t.suggested_title)+'</strong><pre>'+esc(t.body.split('\n').slice(0,6).join('\n'))+'</pre></div>' +
    row(button('编辑模板',() => edit(t)), t.enabled ? button('生成草稿',() => use(t),'button') : '')+'</article>');
  return head('稿件模板','把公告、活动与服务稿件的正文结构保存为可复用模板。',
    button('＋ 创建模板',() => edit(),'button')) +
    (cards.length ? '<div class="template-grid">'+cards.join('')+'</div>' : panel('模板库',detailsPlaceholder('暂无模板')));
}

const oldVersionPanel = openVersions;
openVersions = async function (item) {
  const data = await api('articles/'+item.id+'/revisions');
  if (!data.length) return oldVersionPanel(item);
  const editable = Boolean(item.status && ['DRAFT','RETURNED'].includes(item.status) && is('article'));
  revisionPanel = {item,data,from:data.at(-1).id,to:data[0].id};
  const controls = '<div class="version-tools"><div>' +
    select('原版本','diffFrom',data.map((r) => option(r.id,'第 '+r.revision_no+' 版',revisionPanel.from)).join('')) +
    select('目标版本','diffTo',data.map((r) => option(r.id,'第 '+r.revision_no+' 版',revisionPanel.to)).join('')) +
    '<button type="button" id="compare-revisions" class="button secondary">对比变化</button></div><div id="revision-diff" aria-live="polite"></div></div>';
  const items = data.map((r) => '<article class="versions"><header><div><strong>第 '+r.revision_no+' 版 · '+esc(r.title)+
    '</strong><div class="subtle">'+date(r.changed_at)+'</div></div>' +
    (editable ? '<button type="button" class="tiny" data-restore="'+r.id+'">恢复为新版本</button>' : '') +
    '</header><p>'+esc(r.body)+'</p></article>').join('');
  form('稿件版本',controls + items +
    (is('article') ? '<div class="version-actions"><button type="button" id="duplicate-draft" class="button secondary">复制为新草稿</button></div>' : ''));
};
function renderDiff(model) {
  const rows = model.diff.lines.map((line) => '<div class="diff-line '+esc(line.kind)+'"><span>'+
    esc(line.beforeLine ?? '')+'</span><span>'+esc(line.afterLine ?? '')+'</span><span>'+
    (line.kind === 'add' ? '+' : line.kind === 'remove' ? '−' : ' ')+'</span><code>'+esc(line.text)+'</code></div>').join('');
  return '<section class="diff"><header><strong>第 '+model.before.revision_no+' 版 › 第 '+model.after.revision_no+' 版</strong>'+
    '<span class="diff-add">新增 '+model.diff.additions+'</span><span class="diff-remove">删除 '+model.diff.removals+'</span></header>'+
    (model.titleChanged ? '<p class="diff-meta">标题变更　'+esc(model.before.title)+' → '+esc(model.after.title)+'</p>' : '')+
    (model.categoryChanged ? '<p class="diff-meta">栏目编号变更　'+model.before.category_id+' → '+model.after.category_id+'</p>' : '')+
    (model.diff.coarse ? '<p class="diff-meta">正文行数较多，中间段落按整块显示差异。</p>' : '')+
    '<div class="diff-scroll">'+rows+'</div></section>';
}
dialog.addEventListener('click', async (event) => {
  const target = event.target.closest('#compare-revisions,#duplicate-draft,[data-restore],#audit-download');
  if (!target) return;
  if (target.id === 'audit-download') {
    await downloadAudit(target);
    return;
  }
  if (!revisionPanel) return;
  const {item,data} = revisionPanel;
  if (target.id === 'compare-revisions') {
    target.disabled = true;
    const host = $('revision-diff');
    try {
      const from = dialog.querySelector('[name=diffFrom]').value;
      const to = dialog.querySelector('[name=diffTo]').value;
      const result = await api('articles/'+item.id+'/revision-diff?from='+from+'&to='+to);
      if (host.isConnected) host.innerHTML = renderDiff(result);
    } catch (error) {
      if (host.isConnected) host.textContent = error.message;
    } finally {
      target.disabled = false;
    }
  } else if (target.id === 'duplicate-draft') {
    dialog.close();
    form('复制为草稿',input('新草稿标题','title','','text','maxlength="100" placeholder="留空则以原稿标题生成"'),
      async (f) => { await api('articles/'+item.id+'/duplicate','POST',{title:f.get('title')}); },
      '创建副本');
  } else {
    const version = data.find((r) => String(r.id) === target.dataset.restore);
    dialog.close();
    confirm('恢复版本','将第 '+version.revision_no+' 版保存为新的草稿版本，现有版本记录将保留。',
      () => api('articles/'+item.id+'/revisions/'+version.id+'/restore','POST'));
  }
});


function formFilter(id,values,onChange) {
  view.addEventListener('submit',(event) => {
    if (event.target.id !== id) return;
    event.preventDefault();
    Object.assign(values,Object.fromEntries(new FormData(event.target)));
    if ('page' in values) values.page = 1;
    if (onChange) onChange();
    refresh();
  });
}
formFilter('outline-filter', outlineFilter);
formFilter('queue-filter',queueFilter);
formFilter('audit-search',auditFilter);

function changePage(store,page) {
  store.page = page;
  return refresh();
}
function summaryCard(label,value,detail) {
  return '<div class="summary-card"><span>'+esc(label)+'</span><strong>'+esc(value)+'</strong><small>'+esc(detail)+'</small></div>';
}
async function assignmentDesk() {
  const [report,reviewers] = await Promise.all([api('review-queue?'+queryParams(queueFilter)),api('reviewers')]);
  const {queue,counts} = report;
  const queueModes = [['','全部任务'],['unassigned','待领取'],['mine','我的任务'],['overdue','已逾期']];
  const statuses = [['','全部状态'],['PENDING','待处理'],['APPROVED','已通过'],['RETURNED','已退回']];
  const tabs = '<div class="quick-switch" role="group" aria-label="审核队列快捷筛选">' + queueModes.map(([key,label]) =>
    toggleButton(label,queueFilter.mode === key,() => {Object.assign(queueFilter,{mode:key,page:1,staff:''}); return refresh();})).join('')+'</div>';
  const filter = '<form class="filter" id="queue-filter">'+namedInput('word','按稿件标题检索','search',queueFilter.word,'maxlength="100"')+
    namedSelect('status','审核状态',statuses.map(([id,label]) => option(id,label,queueFilter.status)).join(''))+
    namedSelect('staff','经办人',option('','全部经办人',queueFilter.staff)+reviewers.map((r) => option(r.id,r.name,queueFilter.staff)).join(''))+
    '<button class="button secondary">应用条件</button></form>';
  const rows = queue.records.map((task) => {
    const mine = String(task.assignee_id) === operator;
    const pending = task.status === 'PENDING';
    const canReview = pending && is('review');
    const due = safeDateInput(task.due_at);
    const overdue = pending && due && new Date(due) < new Date();
    const current = task.assignee_name || '尚未分配';
    const actions = [button('处理历史',() => assignmentHistory(task)),
      canReview && !task.assignee_id ? button('领取',() => confirm('领取审核任务','默认在 24 小时内处理。',
        () => api('reviews/'+task.id+'/assignment','PUT',{}))) : '',
      canReview && is('admin') ? button('分配',() => assignReview(task,reviewers)) : '',
      canReview && task.assignee_id && (mine || is('admin')) ? button('释放',() => confirm('释放审核任务',
        '当前经办人是 '+current+'。释放后任务可再次领取。',() => api('reviews/'+task.id+'/assignment','DELETE'))) : ''];
    return ['<strong>'+esc(task.title)+'</strong><div class="subtle">第 '+task.revision_no+' 版 · '+esc(task.category_name)+'</div>',
      tag(task.status),esc(current),due ? '<span class="'+(overdue ? 'text-warning':'')+'">'+date(due)+'</span>' : '—',row(...actions)];
  });
  return head('审核分配与期限','查看待处理任务、指定经办人，并根据期限安排审核顺序。') +
    '<div class="summary-grid">'+summaryCard('累计任务',counts.total,'包括已处理任务')+
    summaryCard('待处理',counts.pending,'稿件仍处于送审状态')+summaryCard('待领取',counts.unassigned,'尚无经办人')+
    summaryCard('已逾期',counts.overdue,'仍待审核且超过期限')+'</div>' +
    panel('审核工作队列',tabs+filter+table(['送审稿件','状态','当前经办人','审核期限','操作'],rows)+pager(queue,(p)=>changePage(queueFilter,p)));
}
function assignReview(task,reviewers) {
  form('分配审核任务','<p>'+esc(task.title)+'</p>'+
    select('审核员','staffId',reviewers.map((r) => option(r.id,r.name,task.assignee_id || operator)).join(''))+
    input('审核期限（留空则为 24 小时后）','dueAt',safeDateInput(task.due_at),'datetime-local',''),
    (f) => api('reviews/'+task.id+'/assignment','PUT',{staffId:Number(f.get('staffId')),dueAt:f.get('dueAt') || null}),'分配');
}
async function assignmentHistory(task) {
  const history = await api('reviews/'+task.id+'/history');
  const labels = {CLAIM:'领取',ASSIGN:'分配',RELEASE:'释放'};
  const events = history.assignments.map((e) => [esc(e.actor_name),esc(labels[e.action] || e.action),esc(e.assignee_name || '—'),date(e.due_at),date(e.created_at)]);
  const decisions = history.conclusions.map((e) => [esc(e.staff_name),tag(e.decision),esc(e.note || '—'),date(e.created_at)]);
  form('审核处理历史','<p class="context-title">'+esc(task.title)+'</p><h3>经办人变更</h3>'+
    table(['操作人','操作','经办人','期限','记录时间'],events)+'<h3>审核结论</h3>'+
    table(['审核员','结论','意见','记录时间'],decisions));
}


// Build the release selection and results into one reviewable step without changing the transactional write endpoint.
function previewSelection(action) {
  const ids = [...view.querySelectorAll('[name=batch]:checked')].map((el) => Number(el.value));
  if (!ids.length) throw new Error('请先勾选要处理的稿件');
  return showBatchPreview(ids,action);
}
async function showBatchPreview(ids,action) {
  const payload = {ids,action};
  const assessment = await api('publications/preview-batch','POST',payload);
  const title = action === 'PUBLISH' ? '确认批量发布' : '确认批量下架';
  const info = assessment.canRun
    ? '全部稿件可处理。提交后服务端会再次校验，任一项失败则整批回滚。'
    : '有稿件不符合操作条件。关闭窗口调整选项。';
  form(title,limitMessage('通过 '+assessment.eligible+' / '+assessment.total,info)+
    table(['稿件','当前状态','预检'],assessment.items.map((a) => [
      esc(a.title),a.status ? tag(a.status) : '—',a.eligible ? '<span class="tag on">可处理</span>' : '<span class="text-warning">'+esc(a.issue)+'</span>'])),
    assessment.canRun ? () => api('publications/batch','POST',payload) : null,'执行');
}
function stepMonth(delta) {
  const [year,month] = currentMonth.split('-').map(Number);
  currentMonth = localYmd(new Date(year,month-1+delta,1)).slice(0,7);
  selectedDay = '';
  return refresh();
}
function showDay(day) {
  selectedDay = day;
  return refresh();
}
function eventCollection(title,items,empty) {
  if (!items.length) return panel(title,detailsPlaceholder(empty));
  return panel(title,table(['时间','稿件','栏目','状态','操作'],items.map((e) => [
    date(e.scheduled_at),esc(e.title),esc(e.category_name),tag(e.status),is('release') ? row(
      button('改期',() => form('修改排期',input('上线时间','scheduledAt',safeDateInput(e.scheduled_at),'datetime-local'),
        (f) => api('publications/'+e.article_id+'/schedule','PUT',{scheduledAt:f.get('scheduledAt')}))),
      button('取消',() => confirm('取消排期',e.title+'将回到已通过状态。',
        () => api('publications/'+e.article_id+'/schedule','DELETE')),'tiny danger')) : '—'])));
}
function calendarGrid(month,events) {
  const [year,number] = month.split('-').map(Number);
  const first = new Date(year,number-1,1);
  const offset = (first.getDay()+6)%7;
  const length = new Date(year,number,0).getDate();
  const days = byDate(events);
  const cells = [];
  for(let i=0;i<Math.ceil((offset+length)/7)*7;i++) {
    const day = new Date(year,number-1,i-offset+1);
    const key = localYmd(day);
    const list = days.get(key) || [];
    const inside = day.getMonth() === number-1;
    const summary = '<span>'+day.getDate()+(key === localToday() ? ' <i>今天</i>':'')+'</span>'+
      list.slice(0,2).map((e) => '<small>'+esc(e.title)+'</small>').join('')+
      (list.length > 2 ? '<small>另有 '+(list.length-2)+' 项</small>' : '');
    cells.push(button(summary,() => showDay(key),
      'calendar-day'+(inside ? '' : ' outside')+(key === selectedDay ? ' current' : ''),!inside));
  }
  return '<div class="calendar-scroll"><div class="calendar-grid">'+['一','二','三','四','五','六','日']
    .map((s) => '<div class="weekday">周'+s+'</div>').join('')+cells.join('')+'</div></div>';
}
async function scheduleDesk() {
  const data = await api('release-calendar?month='+currentMonth);
  const active = data.events.filter((e) => String(e.scheduled_at).slice(0,10) === selectedDay);
  const controls = row(button('上月',() => stepMonth(-1)),button('下月',() => stepMonth(1)),button('本月',() => {
    currentMonth=localToday().slice(0,7); selectedDay=''; return refresh();
  }));
  const toggle = '<div class="quick-switch" role="group" aria-label="排期展示方式">'+
    toggleButton('月历',calendarMode === 'month',() => {calendarMode='month'; return refresh();})+
    toggleButton('列表',calendarMode === 'list',() => {calendarMode='list'; return refresh();})+'</div>';
  const display = calendarMode === 'month' ?
    panel('发布月历 · '+esc(data.month),toggle+calendarGrid(data.month,data.events),controls) +
      (selectedDay ? eventCollection(selectedDay+' 的排期',active,'这一天没有排期') : '') :
    panel('排期月份 · '+esc(data.month),toggle,controls)+eventCollection('当月排期',data.events,'当前月份没有排期');
  const process = is('release') && data.elapsed.length ? button('发布到期稿件',async () => {
    const count = await api('publications/run-due','POST');
    await refresh();
    toast('已处理 '+count+' 篇稿件');
  },'button') : '';
  return head('发布日历','按日期查找计划上线的稿件，处理延期与撤销。',process)+
    labelNumber([['当月排期',data.events.length],['已到期未处理',data.elapsed.length],
      ['涉及栏目',new Set(data.events.map((e) => e.category_name)).size]])+
    display+eventCollection('已到期未发布',data.elapsed,'当前没有到期稿件');
}

function orderedControl(items,index) {
  return row(button('上移',() => moveCuration(index,-1),'tiny',index === 0),
    button('下移',() => moveCuration(index,1),'tiny',index === items.length-1));
}
function moveCuration(index,direction) {
  const adjacent = index+direction;
  if (!curationOrder || adjacent < 0 || adjacent >= curationOrder.length) return;
  [curationOrder[index],curationOrder[adjacent]] = [curationOrder[adjacent],curationOrder[index]];
  return refresh();
}
function topicSample(items) {
  if (!items.length) return detailsPlaceholder('没有对读者可见的稿件。');
  return '<div class="context-body"><ol class="curated-list">'+items.map((a) =>
    '<li><span>'+esc(a.category_name)+'</span><strong>'+esc(a.title)+'</strong><p>'+esc(a.body.slice(0,80))+
    '</p><a class="tiny" href="library.html#article='+a.id+'" target="_blank" rel="noopener">阅读全文</a></li>').join('')+'</ol></div>';
}
async function curationDesk() {
  const listed = await api('topics');
  const activeTopic = listed.find((t) => t.id === curationTopic) || listed[0];
  if (!activeTopic) return head('专题预览与排序','预览专题对读者的呈现，调整页面条目顺序。') + panel('专题',detailsPlaceholder('请先从专题管理创建专题。'));
  curationTopic = activeTopic.id;
  const model = await api('topics/'+activeTopic.id+'/preview');
  const index = new Map(model.all.map((item) => [item.id,item]));
  if (!curationOrder || curationOrder.length !== index.size || curationOrder.some((id) => !index.has(id))) {
    curationOrder = model.all.map((item) => item.id);
  }
  const originalOrder = model.all.map((a) => a.id).join(',');
  const changed = curationOrder.join(',') !== originalOrder;
  const currentRows = curationOrder.map((id) => index.get(id));
  const ranked = new Map(curationOrder.map((id,i) => [id,i]));
  const live = [...model.publicItems].sort((a,b) => ranked.get(a.id)-ranked.get(b.id));
  const editable = is('topic');
  const picker = '<form id="curation-picker" class="filter">'+
    namedSelect('topic','选定专题',listed.map((t) => option(t.id,t.name,activeTopic.id)).join(''))+
    '<button class="button secondary">查看</button></form>';
  const update = editable && changed ? row(
    button('撤销未保存顺序',() => {curationOrder=null; return refresh();}),
    button('保存排序',() => confirm('保存专题顺序','将按上方顺序批量更新当前 '+curationOrder.length+' 个条目。',
      async () => {await api('topics/'+activeTopic.id+'/order','PUT',{articleIds:curationOrder}); curationOrder=null;}),'button')) : '';
  const tableRows = currentRows.map((a,i) => ['<strong>'+esc(a.title)+'</strong><div class="subtle">位置 '+(i+1)+'</div>',
    tag(a.status),'<span class="tag '+(a.visible?'on':'')+'">'+(a.visible?'读者可见':'后台保留')+'</span>',
    editable ? orderedControl(currentRows,i) : '—']);
  const publicLink = activeTopic.enabled ? '<a class="button secondary" href="library.html#topic='+activeTopic.id+'" target="_blank" rel="noopener">打开读者专题</a>' : '';
  return head('专题预览与排序','按读者看到的顺序编排条目，检查暂不公开的稿件。',publicLink)+
    labelNumber([['专题条目',model.all.length],['读者可见',live.length],['暂不可见',model.all.length-live.length]])+
    splitPanels(panel('专题编排',picker+table(['稿件','发布状态','展示状态','调整顺序'],tableRows),update),
      panel(changed ? '按待保存顺序预览' : '读者专题预览',topicSample(live)));
}
view.addEventListener('submit',(event) => {
  if (event.target.id !== 'curation-picker') return;
  event.preventDefault();
  curationTopic = Number(new FormData(event.target).get('topic'));
  curationOrder = null;
  refresh();
});

async function auditDesk() {
  const modes = '<div class="quick-switch" role="group" aria-label="审计工作视图">'+
    toggleButton('操作日志',auditMode==='logs',() => {auditMode='logs'; return refresh();})+
    toggleButton('权限矩阵',auditMode==='matrix',() => {auditMode='matrix'; return refresh();})+'</div>';
  if (auditMode === 'matrix') return head('运营审计中心','核对角色包含的业务权限。')+modes+await permissionMatrix();
  const [model,{staff}] = await Promise.all([api('audit-search?'+queryParams(auditFilter)),api('operators')]);
  const logs = model.logs;
  const allModules = ['','taxonomy','article','review','release','topic','admin'];
  const toolbar = '<form class="filter audit-filter" id="audit-search">'+
    namedSelect('module','业务模块',allModules.map((m) => option(m,names[m] || '全部模块',auditFilter.module)).join(''))+
    namedSelect('actor','经办人',option('','全部经办人',auditFilter.actor)+staff.map((s) => option(s.id,s.name,auditFilter.actor)).join(''))+
    namedSelect('action','操作类型',option('','全部操作',auditFilter.action)+model.actions.map((a) => option(a,names[a]||a,auditFilter.action)).join(''))+
    namedInput('target','对象编号','number',auditFilter.target,'min="1"')+
    '<label>开始日期'+namedInput('from','开始日期','date',auditFilter.from)+'</label>'+
    '<label>结束日期'+namedInput('to','结束日期','date',auditFilter.to)+'</label>'+
    '<button class="button secondary">筛选日志</button>'+
    button('清空条件',() => {Object.assign(auditFilter,{module:'',actor:'',action:'',target:'',from:'',to:'',page:1}); return refresh();})+'</form>';
  const entries = table(['记录编号','时间','经办人','业务模块','动作','对象编号'],logs.records.map((a) => [
    '<span class="subtle">#'+a.id+'</span>',date(a.created_at),esc(a.staff_name),labeled(a.module),labeled(a.action),a.target_id]));
  const exportButton = is('admin') ? button('导出 CSV',() => form('导出审计日志',
    '<p>导出当前条件命中的最新 500 条记录。</p><button type="button" id="audit-download" class="button">下载 CSV</button>'),'button') : '';
  return head('运营审计中心','按时间、经办人和对象编号查事，对当前过滤结果取证。',exportButton)+modes +
    panel('日志检索',toolbar+entries+pager(logs,(p) => changePage(auditFilter,p)));
}
async function permissionMatrix() {
  const {roles,entries} = await api('role-permission-matrix');
  const all = new Map();
  for (const entry of entries) {
    if (!all.has(entry.code)) all.set(entry.code,{title:entry.permission_title,granted:new Set()});
    if (entry.granted) all.get(entry.code).granted.add(entry.role_id);
  }
  return panel('业务权限矩阵',table(['权限',...roles.map((r) => esc(r.title))],Array.from(all,([code,info]) => [
    '<strong>'+esc(info.title)+'</strong><div class="subtle">'+esc(code)+'</div>',
    ...roles.map((r) => info.granted.has(r.id) ? '<span class="tag on">允许</span>' : '<span class="tag">未分配</span>')])))+
    panel('身份使用范围','<div class="context-body">角色切换仅用于本机课堂演示。写接口的权限判断由 Spring AOP 根据当前角色关联执行。</div>');
}
async function downloadAudit(target) {
  target.disabled = true;
  $('form-error').textContent = '';
  let objectUrl;
  try {
    const response = await fetch('api/audit-export?'+queryParams(auditFilter,['page']),{headers:{'X-Demo-Operator':operator}});
    if (!response.ok) throw new Error((await response.json()).message || '导出失败');
    objectUrl = URL.createObjectURL(await response.blob());
    const download = document.createElement('a');
    download.href = objectUrl;
    download.download = 'cms-audit.csv';
    download.click();
    toast('日志已生成');
  } catch (error) {
    $('form-error').textContent = error.message;
  } finally {
    target.disabled = false;
    if (objectUrl) setTimeout(() => URL.revokeObjectURL(objectUrl),1000);
  }
}


