'use strict';
const $ = (id) => document.getElementById(id);
const view = $('view');
const dialog = $('dialog');
const pages = {
  home: ['运营概览', '◫'], articles: ['稿件与版本', '▤'], taxonomy: ['栏目与别名', '▦'],
  review: ['内容审核', '◇'], release: ['发布排期', '◷'], topics: ['专题策展', '▧'], admin: ['人员与审计', '≡']
};
const names = {DRAFT:'草稿', RETURNED:'已退回', IN_REVIEW:'待审核', APPROVED:'已通过', SCHEDULED:'已排期',
  PUBLISHED:'已发布', OFFLINE:'已下架', PENDING:'待处理', taxonomy:'栏目', article:'稿件', review:'审核',
  release:'发布', topic:'专题', admin:'角色',
  PUBLISH:'发布', OFFLINE_ACTION:'下架', RUN_DUE:'到期发布', SCHEDULE:'排期', CREATE:'创建', EDIT:'编辑',
  SUBMIT:'送审', DELETE:'删除', SAVE_CATEGORY:'保存栏目', ADD_ALIAS:'添加别名', DELETE_ALIAS:'移除别名',
  ENABLE_CATEGORY:'启用栏目', DISABLE_CATEGORY:'停用栏目', DELETE_CATEGORY:'删除栏目',
  MOVE_CATEGORY:'移动栏目', SAVE_TEMPLATE:'保存模板', USE_TEMPLATE:'套用模板', DUPLICATE_DRAFT:'复制稿件', RESTORE_REVISION:'恢复版本', CLAIM_REVIEW:'领取审核', ASSIGN_REVIEW:'分配审核', RELEASE_REVIEW:'释放审核', CANCELLED:'已取消', CANCEL_SCHEDULE:'取消排期', REORDER_TOPIC:'批量排序', SAVE_TOPIC:'保存专题', PLACE_ARTICLE:'编排稿件', REMOVE_ARTICLE:'移除稿件', ASSIGN_ROLE:'分配角色'};
const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const labeled = (value) => esc(names[value] || value);
const date = (s) => s ? esc(s.replace('T',' ').slice(0,16)) : '—';
const tag = (s) => '<span class="tag ' + esc(s) + '">' + labeled(s) + '</span>';
const onOff = (on) => '<span class="tag ' + (on ? 'on">启用' : '">停用') + '</span>';
const option = (value, label, selected) => '<option value="' + esc(value) + '"' + (String(selected) === String(value) ? ' selected' : '') + '>' + esc(label) + '</option>';
const link = (label, page) => '<a class="button secondary" href="#' + page + '">' + label + '</a>';
const is = (permission) => grants.includes(permission);
const filters = {page:1, word:'', status:'', category:'', sort:'updated'};
let grants = [];
let operator = localStorage.getItem('cms.operator') || '1';
let active = 'home';
let openTopic = null;
let auditModule = '';
let nextAction = 0;
let actions = new Map();
let sequence = 0;
let notice;
let submitDialog;

async function api(path, method = 'GET', payload) {
  const headers = auth.demo ? {'X-Demo-Operator':operator} : {};
  if (payload !== undefined) headers['Content-Type'] = 'application/json';
  const response = await fetch('api/' + path, {method, headers, body:payload === undefined ? undefined : JSON.stringify(payload)});
  const result = await response.json();
  if (!response.ok || result.code !== 0) throw new Error(result.message || '请求失败');
  return result.data;
}
function toast(message) {
  clearTimeout(notice);
  $('toast').textContent = message;
  $('toast').classList.add('visible');
  notice = setTimeout(() => $('toast').classList.remove('visible'), 2400);
}
function button(label, fn, style = 'tiny', disabled = false) {
  const id = ++nextAction;
  actions.set(id, fn);
  return '<button type="button" class="' + style + '" data-action="' + id + '"' + (disabled ? ' disabled' : '') + '>' + label + '</button>';
}
const row = (...buttons) => '<div class="actions">' + buttons.join('') + '</div>';
const head = (title, description, action = '') => '<div class="pagehead"><div><h1>' + title + '</h1><p>' + description + '</p></div>' + action + '</div>';
const panel = (title, content, action = '') => '<section class="panel"><div class="panelhead"><h2>' + title + '</h2>' + action + '</div>' + content + '</section>';
function table(headers, rows) {
  if (!rows.length) return '<div class="empty">暂无记录</div>';
  return '<div class="scroll"><table><thead><tr>' + headers.map((h) => '<th>' + h + '</th>').join('') +
    '</tr></thead><tbody>' + rows.map((r) => '<tr>' + r.map((c) => '<td>' + (c ?? '—') + '</td>').join('') + '</tr>').join('') + '</tbody></table></div>';
}
function form(title, fields, handler, label = '保存') {
  $('dialog-title').textContent = title;
  $('fields').innerHTML = fields;
  $('form-error').textContent = '';
  $('save').hidden = !handler;
  $('save').disabled = false;
  $('save').textContent = label;
  submitDialog = handler;
  dialog.showModal();
}
const input = (label, name, value = '', type = 'text', extra = 'required') =>
  '<label>' + label + '<input name="' + name + '" type="' + type + '" value="' + esc(value) + '" ' + extra + '></label>';
const select = (label, name, options) => '<label>' + label + '<select name="' + name + '">' + options + '</select></label>';
const area = (label, name, value = '', extra = 'required') => '<label>' + label + '<textarea name="' + name + '" ' + extra + '>' + esc(value) + '</textarea></label>';
function confirm(title, message, callback) { form(title, '<p>' + esc(message) + '</p>', callback, '确认'); }
async function refresh() { await render(); }
async function render() {
  const current = ++sequence;
  active = location.hash.slice(1) in pages ? location.hash.slice(1) : 'home';
  $('crumb').textContent = pages[active][0];
  $('nav').innerHTML = Object.entries(pages).map(([key,[label,icon]]) => '<a href="#' + key + '"' +
    (active === key ? ' aria-current="page"' : '') + '><span class="icon" aria-hidden="true">' + icon + '</span>' + label + '</a>').join('');
  actions = new Map();
  try {
    const html = await screens[active]();
    if (current === sequence) view.innerHTML = html;
  } catch(error) {
    if (current === sequence) view.innerHTML = '<div class="error">' + esc(error.message) + '</div>';
  }
}
async function setIdentity() {
  const {staff} = await api('operators');
  if (!staff.some((s) => String(s.id) === operator)) operator = '1';
  $('identity').innerHTML = staff.map((s) => option(s.id, (s.name === s.role_title ? s.name : s.name + ' · ' + s.role_title), operator)).join('');
  grants = await api('operator-permissions');
}
function categoryOptions(items, selected, allText) {
  return (allText ? option('',allText,selected) : '') +
    items.map((c) => option(c.id, (c.parent_id ? '　↳ ' : '') + c.name, selected)).join('');
}
function articleForm(categories, item) {
  const editable = categories.filter((c) => c.enabled);
  form(item ? '编辑稿件' : '新建稿件', input('标题','title',item?.title || '', 'text','required maxlength="100"') +
    select('所属栏目','categoryId',categoryOptions(editable,item?.category_id)) +
    area('正文','body',item?.body || '', 'required maxlength="4000"'),
    (f) => api('articles' + (item ? '/' + item.id : ''), item ? 'PUT' : 'POST',
      {title:f.get('title'), categoryId:Number(f.get('categoryId')), body:f.get('body')}));
}
async function openVersions(item) {
  const versions = await api('articles/' + item.id + '/revisions');
  form('稿件版本',versions.map((r) => '<div class="versions"><strong>版本 ' + r.revision_no + ' · ' + esc(r.title) +
    '</strong><div class="subtle">' + date(r.changed_at) + '</div><p>' + esc(r.body) + '</p></div>').join(''));
}
const articleTable = (items, actionsFor) => table(['稿件','所属栏目','状态','更新时间','操作'], items.map((a) => [
  '<div class="clip"><strong>' + esc(a.title) + '</strong></div><span class="subtle">#' + a.id + '</span>',
  esc(a.category_name), tag(a.status), date(a.updated_at), actionsFor(a)]));
async function home() {
  const [all, review, published, schedule, {categories}] = await Promise.all([
    api('articles?size=5'),api('articles?status=IN_REVIEW&size=1'), api('articles?status=PUBLISHED&size=1'),
    api('articles?status=SCHEDULED&size=1'),api('categories')]);
  const tiles = [[all.total,'全部稿件','articles','▤'],[review.total,'待审核','review','◇'],
    [schedule.total,'待发布排期','release','◷'],[published.total,'已发布','release','↑']];
  return '<section class="hero"><h1>内容运营工作台</h1><p>在一个工作台内编写、审核和发布企业内容。</p>' +
    (is('article') ? button('＋ 新建稿件',() => articleForm(categories),'button') : link('查看稿件','articles')) + '</section>' +
    '<div class="metrics">' + tiles.map(([total,label,to,icon]) => '<a class="metric" href="#' + to + '"><i>' + icon + '</i><span>' +
      label + '</span><strong>' + total + '</strong></a>').join('') + '</div>' +
    panel('最近更新',articleTable(all.records,(a) => button('查看版本',() => openVersions(a))),link('查看全部','articles'));
}
async function articles() {
  const query = new URLSearchParams(Object.entries(filters).filter(([,v]) => v !== ''));
  const [data,{categories}] = await Promise.all([api('articles?' + query),api('categories')]);
  const statuses = ['DRAFT','RETURNED','IN_REVIEW','APPROVED','SCHEDULED','PUBLISHED','OFFLINE'];
  const toolbar = '<form id="filters" class="filter"><input name="word" placeholder="搜索稿件标题" aria-label="搜索稿件标题" value="' +
    esc(filters.word) + '"><select name="status" aria-label="稿件状态">' + option('','全部状态',filters.status) +
    statuses.map((s) => option(s,names[s],filters.status)).join('') + '</select><select name="category" aria-label="所属栏目">' +
    categoryOptions(categories,filters.category,'全部栏目') + '</select><select name="sort" aria-label="排序">' +
    option('updated','最近更新',filters.sort) + option('title','按标题排序',filters.sort) +
    '</select><button class="button secondary">筛选</button></form>';
  const list = articleTable(data.records,(a) => {
    const draft = ['DRAFT','RETURNED'].includes(a.status);
    return row(button('版本',() => openVersions(a)),
      draft && is('article') ? button('编辑',() => articleForm(categories,a)) : '',
      draft && is('submit') ? button('送审',() => confirm('提交审核',a.title,() => api('articles/'+a.id+'/review','POST'))) : '',
      draft && is('article') ? button('删除',() => confirm('删除稿件',a.title,() => api('articles/'+a.id,'DELETE')),'tiny danger') : '');
  });
  const last = Math.max(1,Math.ceil(data.total / data.size));
  const paging = '<div class="pagebar row"><span class="subtle">共 ' + data.total + ' 条 · ' + filters.page + ' / ' + last + '</span>' +
    button('上一页',() => { filters.page--; return refresh(); },'tiny',filters.page <= 1) +
    button('下一页',() => { filters.page++; return refresh(); },'tiny',filters.page >= last) + '</div>';
  return head('稿件与版本','检索稿件、记录修改版本并提交审核。',is('article') ? button('＋ 新建稿件',() => articleForm(categories),'button') : '') +
    '<section class="panel">' + toolbar + list + paging + '</section>';
}
async function taxonomy() {
  const {categories,aliases} = await api('categories');
  const byId = new Map(categories.map((c) => [c.id,c]));
  const editable = is('taxonomy');
  function edit(c) {
    form(c ? '编辑栏目' : '新建栏目',input('名称','name',c?.name || '','text','required maxlength="60"') +
      (c ? '' : select('父栏目','parentId',categoryOptions(categories.filter((x) => x.enabled),'','根栏目'))) +
      input('排序','sortOrder',c?.sort_order ?? 10,'number','min="0" max="9999" required'),
      (f) => api(c ? 'categories/'+c.id : 'categories', c ? 'PUT' : 'POST',
        {name:f.get('name'),parentId:f.get('parentId') ? Number(f.get('parentId')) : null,sortOrder:Number(f.get('sortOrder'))}));
  }
  return head('栏目与别名','维护栏目层级、显示顺序和别名。',editable ? button('＋ 新建栏目',() => edit(),'button') : '') +
    panel('栏目结构',table(['栏目','父栏目','排序','状态','操作'],categories.map((c) => [
      esc(c.name),esc(byId.get(c.parent_id)?.name || '根栏目'),c.sort_order,onOff(c.enabled), editable ? row(
        button('编辑',() => edit(c)),button(c.enabled ? '停用' : '启用',() => confirm(c.enabled ? '停用栏目' : '启用栏目',c.name,
          () => api('categories/'+c.id,'PATCH',{enabled:!c.enabled}))),
        button('加别名',() => form('为 '+c.name+' 添加别名',input('别名','name','','text','required maxlength="60"'),
          (f) => api('categories/'+c.id+'/aliases','POST',{name:f.get('name')}))),
        button('删除',() => confirm('删除栏目',c.name,() => api('categories/'+c.id,'DELETE')),'tiny danger')) : '—']))) +
    panel('栏目别名',table(['别名','所属栏目','操作'],aliases.map((a) => [esc(a.alias_name),esc(byId.get(a.category_id)?.name),
      editable ? button('移除',() => confirm('移除栏目别名',a.alias_name,() => api('category-aliases/'+a.id,'DELETE')),'tiny danger') : '—'])));
}
async function review() {
  const items = await api('reviews');
  return head('内容审核','按送审时的稿件版本处理申请，退回时填写修改意见。') +
    panel('审核任务',table(['稿件','送审版本','状态','提交时间','操作'],items.map((r) => [
      esc(r.title),'第 '+r.revision_no+' 版',tag(r.status),date(r.created_at),row(
        button('稿件版本',() => openVersions({id:r.article_id})),
        button('处理记录',async () => {
          const data = await api('reviews/'+r.id+'/events');
          form('审核处理记录',table(['审核员','结论','意见','时间'],data.map((e) => [esc(e.staff_name),tag(e.decision),esc(e.note || '—'),date(e.created_at)])));
        }),
        r.status === 'PENDING' && is('review') ? button('审核',() => form('审核 · '+r.title,
          select('结论','decision',option('APPROVED','通过')+option('RETURNED','退回')) +
          area('意见（退回必填）','note','','maxlength="500"'),
          (f) => api('reviews/'+r.id,'PUT',{decision:f.get('decision'),note:f.get('note')}),'提交结论')) : '')])));
}
async function release() {
  const [pub,approved,scheduled,published,offline] = await Promise.all(['publications',...['APPROVED','SCHEDULED','PUBLISHED','OFFLINE']
    .map((s) => 'articles?status='+s+'&size=100')].map((s) => api(s)));
  const items = [approved,scheduled,published,offline].flatMap((r) => r.records);
  const editable = is('release');
  const batch = previewSelection;
  return head('发布排期','设置上线时间，处理到期稿件，执行批量发布或下架。',editable ?
    button('处理到期排期',async () => { const n = await api('publications/run-due','POST'); await refresh(); toast('已发布 '+n+' 篇到期稿件'); },'button') : '') +
    panel('发布操作',table(['选择','稿件','状态','操作'],items.map((a) => [
      editable ? '<input class="check" name="batch" type="checkbox" aria-label="选择 '+esc(a.title)+'" value="'+a.id+'">' : '—',
      esc(a.title),tag(a.status),editable && ['APPROVED','SCHEDULED'].includes(a.status) ?
        button('设置排期',() => form('排期 · '+a.title,input('上线时间','scheduledAt','','datetime-local'),
          (f) => api('publications/'+a.id+'/schedule','PUT',{scheduledAt:f.get('scheduledAt')}))) : '—'])),
      editable ? row(button('批量发布',() => batch('PUBLISH')),button('批量下架',() => batch('OFFLINE'))) : '') +
    panel('发布台账',table(['稿件','状态','计划时间','最后处理','操作'],pub.map((p) => [
      esc(p.title),tag(p.status),date(p.scheduled_at),date(p.changed_at),button('发布历史',async () => {
        const data = await api('publications/'+p.id+'/events');
        form('发布历史',table(['操作','经办人','时间'],data.map((e) => [labeled(e.action),esc(e.staff_name),date(e.created_at)])));
      })])));
}
async function topics() {
  const all = await api('topics');
  const topic = all.find((t) => t.id === openTopic);
  const editable = is('topic');
  function edit(t) {
    form(t ? '编辑专题' : '新建专题',input('名称','name',t?.name || '','text','required maxlength="70"') +
      area('简介','intro',t?.intro || '','required maxlength="500"') +
      select('状态','enabled',option('true','启用',t?.enabled ?? true)+option('false','停用',t?.enabled ?? true)),
      (f) => api(t ? 'topics/'+t.id : 'topics', t ? 'PUT' : 'POST',
        {name:f.get('name'),intro:f.get('intro'),enabled:f.get('enabled') === 'true'}));
  }
  let details = '';
  if (topic) {
    const items = await api('topics/'+topic.id+'/articles');
    const place = (existing) => async () => {
      const published = existing ? null : await api('articles?status=PUBLISHED&size=100');
      form(existing ? '调整稿件排序' : '添加已发布稿件',
        (existing ? '<p>'+esc(existing.title)+'</p>' : select('稿件','article',published.records.map((a) => option(a.id,a.title)).join(''))) +
        input('排序','sortOrder',existing?.sort_order ?? 10,'number','min="0" max="9999" required'),
        (f) => api('topics/'+topic.id+'/articles/'+(existing?.id || f.get('article')),'PUT',{sortOrder:Number(f.get('sortOrder'))}));
    };
    details = panel(esc(topic.name)+' · 专题稿件',table(['标题','状态','排序','操作'],items.map((a) => [
      esc(a.title),tag(a.status),a.sort_order,editable ? row(a.status === 'PUBLISHED' ? button('排序',place(a)) : '',
      button('移除',() => confirm('移除专题稿件',a.title,() => api('topics/'+topic.id+'/articles/'+a.id,'DELETE')),'tiny danger')) : '—'])),
      editable ? button('添加稿件',place()) : '');
  }
  return head('专题策展','把已发布稿件组成专题，设置呈现顺序。',editable ? button('＋ 新建专题',() => edit(),'button') : '') +
    panel('专题列表',table(['专题','简介','稿件数','状态','操作'],all.map((t) => [
      esc(t.name),'<div class="clip">'+esc(t.intro)+'</div>',t.item_count,onOff(t.enabled),row(
        button(openTopic === t.id ? '收起' : '编排',() => {openTopic = openTopic === t.id ? null : t.id; return refresh();}),
        editable ? button('编辑',() => edit(t)) : '')]))) + details;
}
async function admin() {
  const [{staff,roles},audit] = await Promise.all([api('operators'),api('audit?module='+encodeURIComponent(auditModule))]);
  const modules = ['', 'taxonomy','article','review','release','topic','admin'];
  return head('人员与审计','查看演示角色、分配业务权限并追踪重要变更。') +
    panel('演示人员',table(['成员','当前角色','状态','操作'],staff.map((s) => [esc(s.name),esc(s.role_title),onOff(s.enabled),
      s.id !== 1 && is('admin') ? button('分配角色',() => form('分配角色 · '+s.name,
        select('角色','roleId',roles.map((r) => option(r.id,r.title,s.role_id)).join('')),
        async (f) => { await api('operators/'+s.id+'/role','PUT',{roleId:Number(f.get('roleId'))}); await setIdentity(); })) : '—']))) +
    panel('操作日志',table(['时间','经办人','模块','操作','对象编号'],audit.map((l) => [
      date(l.created_at),esc(l.staff_name),labeled(l.module),labeled(l.action),l.target_id])),
      '<select id="audit-module" aria-label="按业务筛选日志">' + modules.map((m) => option(m,names[m]||'全部模块',auditModule)).join('') + '</select>');
}
const screens = {home, articles, taxonomy, review, release, topics, admin};
view.addEventListener('click',async (event) => {
  const hit = event.target.closest('button[data-action]');
  if (!hit) return;
  hit.disabled = true;
  try { await actions.get(Number(hit.dataset.action))?.(); }
  catch(error) { toast(error.message); }
  finally { if (hit.isConnected) hit.disabled = false; }
});
view.addEventListener('submit',(event) => {
  if (event.target.id !== 'filters') return;
  event.preventDefault();
  Object.assign(filters,Object.fromEntries(new FormData(event.target)),{page:1});
  refresh();
});
view.addEventListener('change',(event) => {
  if (event.target.id === 'audit-module') { auditModule = event.target.value; refresh(); }
});
$('dialog-form').addEventListener('submit',async (event) => {
  event.preventDefault();
  if (!submitDialog) return;
  const save = $('save');
  save.disabled = true;
  try {
    await submitDialog(new FormData(event.target));
    dialog.close();
    await afterSave();
    toast('操作成功');
  } catch(error) { $('form-error').textContent = error.message; }
  finally { save.disabled = false; }
});
dialog.querySelectorAll('.close').forEach((b) => b.addEventListener('click',() => dialog.close()));
$('identity').addEventListener('change',async (event) => {
  operator = event.target.value;
  localStorage.setItem('cms.operator',operator);
  try { grants = await api('operator-permissions'); await refresh(); }
  catch(error) { toast(error.message); }
});
const auth = { demo:false, signedIn:false };
function showAuthWelcome() {
  $('crumb').textContent = '账号入口';
  $('nav').innerHTML = '';
  $('identity-area').hidden = true;
  $('logout').hidden = true;
  view.innerHTML = '<section class="hero"><h1>登录内容运营工作台</h1><p>使用运营账号管理稿件、审核与发布。</p>' +
    '<button class="button" type="button" id="begin-login">登录</button> ' +
    '<button class="button" type="button" id="begin-register">注册编辑账号</button></section>';
}
function openAccountForm(signup) {
  const cells = input('用户名','username','','text','required minlength="3" maxlength="30" autocomplete="username"') +
    (signup ? input('显示名称','displayName','','text','required maxlength="40"') : '') +
    input('密码','password','','password',signup ? 'required minlength="10" maxlength="120" autocomplete="new-password"' :
      'required maxlength="120" autocomplete="current-password"');
  form(signup ? '注册编辑账号' : '登录运营工作台',cells,async (f) => {
    const username=f.get('username'), password=f.get('password');
    if (signup) await api('auth/register','POST',{username,displayName:f.get('displayName'),password});
    await api('auth/login','POST',{username,password});
    await syncAccount();
  },signup ? '注册并登录' : '登录');
}
async function syncAccount() {
  const status = await api('auth/session');
  auth.demo=status.demo;
  auth.signedIn=status.authenticated;
  if (!auth.demo && !auth.signedIn) {
    grants=[];
    showAuthWelcome();
    return false;
  }
  if (auth.signedIn) operator=String(status.id);
  $('identity-area').hidden=false;
  $('logout').hidden=!auth.signedIn;
  $('identity-label').textContent=auth.demo && !auth.signedIn ? '演示角色' : '当前账号';
  $('identity').disabled=!auth.demo || auth.signedIn;
  await setIdentity();
  return true;
}
async function afterSave() {
  if (auth.demo || auth.signedIn) await refresh();
  else showAuthWelcome();
}
view.addEventListener('click',(e)=>{
  if(e.target.id==='begin-login') openAccountForm(false);
  if(e.target.id==='begin-register') openAccountForm(true);
});
$('logout').addEventListener('click',async()=>{
  try {
    await api('auth/logout','POST',{});
    await syncAccount();
    toast('已退出');
  } catch(error){ toast(error.message); }
});
window.addEventListener('hashchange',()=> { if (auth.demo || auth.signedIn) refresh(); });
syncAccount().then((ready)=>{if(ready) return render();}).catch((error)=>{view.textContent=error.message;});




