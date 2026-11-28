'use strict';
const root = document.getElementById('library');
const filter = {word:'',category:'',page:1};
let lastNavigation = 0;
const safe = (value) => String(value ?? '').replace(/[&<>"']/g,(c) => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const time = (value) => value ? safe(String(value).replace('T',' ').slice(0,16)) : '';
const named = (value,label,current) => '<option value="'+safe(value)+'"'+(String(current) === String(value) ? ' selected' : '')+'>'+safe(label)+'</option>';

async function read(path) {
  const result = await fetch('api/library'+path);
  const reply = await result.json();
  if (!result.ok || reply.code !== 0) throw new Error(reply.message || '无法读取内容');
  return reply.data;
}
function hero(title,desc) {
  return '<section class="library-hero"><h1>'+safe(title)+'</h1><p>'+safe(desc)+'</p></section>';
}
function panel(title,html) {
  return '<section class="reader-panel"><h2>'+safe(title)+'</h2>'+html+'</section>';
}
function empty(text) { return '<div class="reader-empty">'+safe(text)+'</div>'; }
function crumb(text) {
  return '<p class="reader-crumb"><a href="#">全部内容</a> ／ '+safe(text)+'</p>';
}
function articleList(items) {
  if (!items.length) return empty('没有符合当前条件的已发布内容。');
  return '<ul class="reader-list">'+items.map((item) => '<li><span class="reader-kicker">'+safe(item.category_name)+'</span>'+
    '<span class="reader-date">'+time(item.updated_at)+'</span><h3><a href="#article='+item.id+'">'+safe(item.title)+'</a></h3><p>'+
    safe(item.excerpt || item.body?.slice(0,115))+'</p></li>').join('')+'</ul>';
}
function topicsList(items) {
  if (!items.length) return empty('暂无读者可见专题。');
  return '<ul class="topic-list">'+items.map((item) => '<li><span class="reader-kicker">'+item.item_count+
    ' 篇已发布内容</span><h3><a href="#topic='+item.id+'">'+safe(item.name)+'</a></h3><p>'+safe(item.intro)+'</p></li>').join('')+'</ul>';
}
function getQuery() {
  const values = new URLSearchParams();
  values.set('page',filter.page);
  if (filter.word) values.set('word',filter.word);
  if (filter.category) values.set('category',filter.category);
  return '?'+values;
}
function search(categories) {
  return '<form class="reader-tools" id="search"><input name="word" type="search" maxlength="100" aria-label="搜索已发布内容" placeholder="标题、栏目或别名" value="'+
    safe(filter.word)+'"><select name="category" aria-label="选择栏目">'+named('','全部栏目',filter.category)+categories.map((r) =>
      named(r.id,r.name+'（'+r.article_count+'）',filter.category)).join('')+
    '</select><button type="submit" class="reader-button">检索</button></form>';
}
function pages(data) {
  const total = Math.max(1,Math.ceil(data.total / data.size));
  return '<div class="reader-pager"><span>第 '+data.page+' / '+total+' 页</span>'+
    '<button class="reader-button" data-page="'+(data.page-1)+'"'+(data.page <= 1 ? ' disabled' : '')+'>上一页</button>'+
    '<button class="reader-button" data-page="'+(data.page+1)+'"'+(data.page >= total ? ' disabled' : '')+'>下一页</button></div>';
}
async function list() {
  const data = await read(getQuery());
  return hero('企业内容阅览室','浏览已公开的企业动态、服务信息和精选专题。')+
    '<div class="reader-grid"><div>'+panel('已发布内容',search(data.categories)+articleList(data.articles.records)+pages(data.articles))+
    '</div><div>'+panel('精选专题',topicsList(data.topics))+'</div></div>';
}
async function onlyTopics() {
  const {topics} = await read('?size=1');
  return crumb('全部专题')+hero('全部专题','按主题阅读已发布内容。')+panel('专题列表',topicsList(topics));
}
async function showTopic(id) {
  const {topic,items} = await read('/topics/'+id);
  return crumb(topic.name)+hero(topic.name,topic.intro)+panel('专题文章',articleList(items));
}
async function showArticle(id) {
  const story = await read('/articles/'+id);
  return crumb(story.category_name)+'<article class="reader-article"><header class="article-title"><span class="reader-kicker">'+safe(story.category_name)+
    '</span><h1>'+safe(story.title)+'</h1><p>更新时间　'+time(story.updated_at)+'</p></header><div class="article-body">'+safe(story.body)+'</div></article>';
}
async function renderLibrary() {
  const turn = ++lastNavigation;
  const route = new URLSearchParams(location.hash.slice(1));
  const article = route.get('article'), topic = route.get('topic');
  try {
    let html;
    if (article && /^\d+$/.test(article)) html = await showArticle(article);
    else if (topic && /^\d+$/.test(topic)) html = await showTopic(topic);
    else if (route.has('topics')) html = await onlyTopics();
    else html = await list();
    if (turn === lastNavigation) root.innerHTML = html;
  } catch (error) {
    if (turn !== lastNavigation) return;
    root.innerHTML = '<div class="reader-error"><h1>暂时无法打开内容</h1><p>'+safe(error.message)+
      '</p><a class="reader-button" href="#">返回已发布内容</a></div>';
  }
}
root.addEventListener('submit',(e) => {
  if (e.target.id !== 'search') return;
  e.preventDefault();
  Object.assign(filter,Object.fromEntries(new FormData(e.target)),{page:1});
  renderLibrary();
});
root.addEventListener('click',(e) => {
  const target = e.target.closest('[data-page]');
  if (!target) return;
  filter.page = Number(target.dataset.page);
  renderLibrary();
});
window.addEventListener('hashchange',() => {window.scrollTo(0,0); renderLibrary();});
renderLibrary();

