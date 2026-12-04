/* JobFlow interactive prototype — frontend only, mock AI, localStorage persistence. */
(() => {
  'use strict';

  const { EXAMS, MOCK_QUESTIONS, seedState } = window.JF_DATA;
  const STORAGE_KEY = 'jobflow-prototype-v1';

  /* ------------------------------------------------------------------ */
  /* Helpers                                                             */
  /* ------------------------------------------------------------------ */

  const $ = (sel, root = document) => root.querySelector(sel);
  const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));

  function esc(value) {
    return String(value == null ? '' : value).replace(/[&<>"']/g, (char) => {
      switch (char) {
        case '&': return '&amp;';
        case '<': return '&lt;';
        case '>': return '&gt;';
        case '"': return '&quot;';
        case "'": return '&#39;';
        default: return char;
      }
    });
  }

  function uid(prefix = 'id') {
    return `${prefix}_${Date.now().toString(36)}${Math.random().toString(36).slice(2, 7)}`;
  }

  function now() {
    const d = new Date();
    const p = (n) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
  }

  function todayISO() {
    const d = new Date();
    const p = (n) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
  }

  function val(id) {
    const el = document.getElementById(id);
    return el ? el.value : '';
  }

  function shuffle(list) {
    const arr = [...list];
    for (let i = arr.length - 1; i > 0; i -= 1) {
      const j = Math.floor(Math.random() * (i + 1));
      [arr[i], arr[j]] = [arr[j], arr[i]];
    }
    return arr;
  }

  function groupByPassage(list) {
    const groups = new Map();
    list.forEach((question) => {
      const key = question.passage ? `passage:${question.passage.text}` : `question:${question.id}`;
      if (!groups.has(key)) groups.set(key, []);
      groups.get(key).push(question);
    });
    return [...groups.values()].flat();
  }

  function isJapanese(text) {
    return /[぀-ヿ]/.test(String(text || ''));
  }

  /* ------------------------------------------------------------------ */
  /* UI language                                                         */
  /* ------------------------------------------------------------------ */

  const I18N_TEXT_SKIP = [
    'textarea',
    '.bubble',
    '.jp-text',
    '.answer-text',
    '.question-stem',
    '.option-text',
    '.candidate-text',
    '.translation-q',
    '.project-card h3',
    '.project-card p',
    '.project-hero h2',
    '.project-hero p',
    '.info-row dd',
    '.history-block',
    '.round-main strong',
    '.attachment-row .name',
    '.file-name',
    '.lang-btn',
    '[data-no-i18n]'
  ].join(',');

  function isJa() {
    return state.settings && state.settings.uiLanguage === 'ja';
  }

  function t(key, vars) {
    const dict = window.JF_I18N && window.JF_I18N.ja;
    const template = isJa() && dict && Object.prototype.hasOwnProperty.call(dict, key)
      ? dict[key]
      : key;
    if (!vars) return template;
    return String(template).replace(/\{(\w+)\}/g, (_, name) => (
      vars[name] == null ? '' : String(vars[name])
    ));
  }

  function translateText(text) {
    if (!isJa() || !text) return text;
    const dict = window.JF_I18N && window.JF_I18N.ja;
    if (!dict) return text;
    const raw = String(text);
    const trimmed = raw.trim();
    if (!trimmed) return raw;
    const translated = Object.prototype.hasOwnProperty.call(dict, trimmed) ? dict[trimmed] : null;
    if (translated == null) return raw;
    return raw.replace(trimmed, translated);
  }

  function translateUI(root = document) {
    if (!isJa() || !root) return;
    const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, {
      acceptNode(node) {
        if (!node.nodeValue || !node.nodeValue.trim()) return NodeFilter.FILTER_REJECT;
        const parent = node.parentElement;
        if (!parent) return NodeFilter.FILTER_REJECT;
        if (parent.closest(I18N_TEXT_SKIP)) return NodeFilter.FILTER_REJECT;
        return NodeFilter.FILTER_ACCEPT;
      }
    });
    const nodes = [];
    let node;
    while ((node = walker.nextNode())) nodes.push(node);
    nodes.forEach((textNode) => {
      textNode.nodeValue = translateText(textNode.nodeValue);
    });

    root.querySelectorAll('[placeholder],[title],[aria-label]').forEach((el) => {
      if (el.closest(I18N_TEXT_SKIP)) return;
      ['placeholder', 'title', 'aria-label'].forEach((attr) => {
        const value = el.getAttribute(attr);
        if (!value) return;
        const translated = translateText(value);
        if (translated !== value) el.setAttribute(attr, translated);
      });
    });
  }

  function updateLanguageButton() {
    const label = $('#lang-label');
    if (label) label.textContent = isJa() ? '中文' : '日本語';
    const button = $('#lang-toggle');
    if (button) {
      button.title = isJa() ? '中国語に切り替える' : '切换为日语界面';
      button.setAttribute('aria-label', button.title);
    }
  }

  function setLanguage(language) {
    state.settings.uiLanguage = language === 'ja' ? 'ja' : 'zh';
    saveState();
    closeSidebar();
    closeModal();
    renderShell();
    renderRoute();
  }

  function toggleLanguage() {
    setLanguage(isJa() ? 'zh' : 'ja');
  }

  function countAnswers(session) {
    return (session.messages || []).filter((m) => m.role === 'user').length;
  }

  function pairMessages(session) {
    const pairs = [];
    let current = null;
    (session.messages || []).forEach((message, index) => {
      if (message.role === 'ai') {
        current = { q: message, qIndex: index, a: null, aIndex: null };
        pairs.push(current);
      } else if (message.role === 'user' && current && !current.a) {
        current.a = message;
        current.aIndex = index;
      }
    });
    return pairs;
  }

  function normalizeExam(value) {
    const raw = String(value || '').trim();
    if (!raw) return null;
    if (EXAMS[raw]) return raw;
    const lower = raw.toLowerCase();
    if (EXAMS[lower]) return lower;
    for (const [key, exam] of Object.entries(EXAMS)) {
      if (exam.name === raw || exam.short === raw) return key;
    }
    return null;
  }

  /* ------------------------------------------------------------------ */
  /* Icons                                                               */
  /* ------------------------------------------------------------------ */

  const ICONS = {
    plus: '<path d="M12 5v14M5 12h14"/>',
    folder: '<path d="M3 7a2 2 0 0 1 2-2h5l2 2h7a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7z"/>',
    mic: '<rect x="9" y="2" width="6" height="12" rx="3"/><path d="M5 10a7 7 0 0 0 14 0"/><path d="M12 17v5"/>',
    book: '<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/>',
    award: '<circle cx="12" cy="8" r="6"/><path d="M8.5 13.5 7 22l5-3 5 3-1.5-8.5"/>',
    settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.9l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.9-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1-1.5 1.7 1.7 0 0 0-1.9.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.9 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1 1.7 1.7 0 0 0-.3-1.9l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.9.3h.1a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.9-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.9v.1a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
    'chevron-right': '<path d="m9 18 6-6-6-6"/>',
    'arrow-left': '<path d="m15 18-6-6 6-6"/>',
    'arrow-right': '<path d="M5 12h14"/><path d="m13 6 6 6-6 6"/>',
    menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
    sparkles: '<path d="M12 3l1.8 4.2L18 9l-4.2 1.8L12 15l-1.8-4.2L6 9l4.2-1.8L12 3z"/><path d="M19 14l.9 2.1L22 17l-2.1.9L19 20l-.9-2.1L16 17l2.1-.9L19 14z"/>',
    check: '<path d="m5 12 4 4L19 6"/>',
    x: '<path d="M6 6l12 12"/><path d="M18 6 6 18"/>',
    trash: '<path d="M3 6h18"/><path d="M8 6V4h8v2"/><path d="M6 6l1 14h10l1-14"/>',
    edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4 12.5-12.5z"/>',
    message: '<path d="M21 15a4 4 0 0 1-4 4H8l-5 3V7a4 4 0 0 1 4-4h10a4 4 0 0 1 4 4v8z"/>',
    clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    building: '<path d="M4 21V5a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v16"/><path d="M16 9h4v12"/><path d="M8 7h4M8 11h4M8 15h4M8 19h4"/>',
    briefcase: '<rect x="3" y="7" width="18" height="13" rx="2"/><path d="M8 7V5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/><path d="M3 13h18"/>',
    file: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/>',
    upload: '<path d="M12 16V4"/><path d="m7 9 5-5 5 5"/><path d="M4 20h16"/>',
    download: '<path d="M12 4v12"/><path d="m7 11 5 5 5-5"/><path d="M4 20h16"/>',
    alert: '<path d="M12 9v4"/><circle cx="12" cy="17" r=".5"/><path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z"/>',
    refresh: '<path d="M21 12a9 9 0 1 1-2.6-6.4"/><path d="M21 3v6h-6"/>',
    play: '<path d="m8 5 11 7-11 7V5z"/>',
    translate: '<path d="M4 5h8"/><path d="M8 3v2c0 4-2.5 7-6 8"/><path d="M6 9c1 2 3 4 5 5"/><path d="M14 21l4-10 4 10"/><path d="M15.5 17h5"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5"/><circle cx="12" cy="8" r=".5"/>',
    target: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1"/>',
    list: '<path d="M8 6h13M8 12h13M8 18h13"/><path d="M3 6h.01M3 12h.01M3 18h.01"/>',
    globe: '<circle cx="12" cy="12" r="9"/><path d="M3 12h18"/><ellipse cx="12" cy="12" rx="4.5" ry="9"/>'
  };

  function icon(name, size = 18) {
    return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name] || ''}</svg>`;
  }

  /* ------------------------------------------------------------------ */
  /* State & persistence                                                 */
  /* ------------------------------------------------------------------ */

  function normalizeState(input) {
    const s = input && typeof input === 'object' ? input : {};
    s.projects = Array.isArray(s.projects) ? s.projects : [];
    s.interviews = Array.isArray(s.interviews) ? s.interviews : [];
    s.questions = Array.isArray(s.questions) ? s.questions : [];
    s.qualifications = Array.isArray(s.qualifications) ? s.qualifications : [];
    s.settings = s.settings || { aiConfigured: true, endpoint: '', apiKey: '', model: '' };
    s.settings.uiLanguage = s.settings.uiLanguage === 'ja' ? 'ja' : 'zh';
    s.projects.forEach((project) => {
      project.company = project.company || { name: '', nature: '', address: '', scope: '' };
      project.caseInfo = project.caseInfo || { title: '', description: '' };
      project.selfIntro = project.selfIntro || { final: '', pending: null, attachments: [] };
      project.selfIntro.attachments = project.selfIntro.attachments || [];
      project.aiChat = Array.isArray(project.aiChat) ? project.aiChat : [];
      project.rounds = Array.isArray(project.rounds) ? project.rounds : [];
      project.rounds.forEach((round) => {
        round.reverseQuestions = Array.isArray(round.reverseQuestions) ? round.reverseQuestions : [];
        round.qa = Array.isArray(round.qa) ? round.qa : [];
        round.review = round.review || '';
        round.reviewAt = round.reviewAt || '';
      });
    });
    return s;
  }

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (raw) return normalizeState(JSON.parse(raw));
    } catch (error) {
      console.warn('Failed to load prototype state:', error);
    }
    const seeded = normalizeState(seedState());
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(seeded));
    } catch (error) {
      console.warn('Failed to persist prototype state:', error);
    }
    return seeded;
  }

  function saveState() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch (error) {
      console.warn('Failed to persist prototype state:', error);
    }
  }

  let state = loadState();
  const ui = {
    projectSearch: '',
    projectType: 'all',
    reverseCandidates: null,
    reverseTarget: null,
    practice: null,
    importResult: null,
    mockBusy: null,
    chatBusy: null,
    sidebarOpen: false,
    confirmFn: null
  };

  /* ------------------------------------------------------------------ */
  /* Data access                                                         */
  /* ------------------------------------------------------------------ */

  const getProject = (id) => state.projects.find((p) => p.id === id);
  const getSession = (id) => state.interviews.find((s) => s.id === id);

  function getRound(project, roundId) {
    return (project.rounds || []).find((r) => r.id === roundId);
  }

  function projectTitle(project) {
    if (project.type === 'case' && project.caseInfo.title) {
      return `${project.company.name} · ${project.caseInfo.title}`;
    }
    return `${project.company.name}（公司面试）`;
  }

  function projectSubtitle(project) {
    return project.caseInfo.title || (project.type === 'case' ? '案件面试' : '公司面试');
  }

  function typeBadge(project) {
    return project.type === 'case'
      ? '<span class="badge badge-case">案件面试</span>'
      : '<span class="badge badge-company">公司面试</span>';
  }

  function roundStatus(round) {
    if (round.review) return { label: '已复盘', tone: 'success' };
    if ((round.qa || []).length) return { label: '已记录', tone: 'warn' };
    return { label: '未记录', tone: 'neutral' };
  }

  function badge(label, tone = 'neutral') {
    return `<span class="badge badge-${tone}">${esc(label)}</span>`;
  }

  function examQuestions(examKey) {
    return state.questions.filter((q) => q.exam === examKey);
  }

  function examCategories(examKey) {
    return [...new Set(examQuestions(examKey).map((q) => q.category).filter(Boolean))];
  }

  function examStats(examKey) {
    const questions = examQuestions(examKey);
    return {
      total: questions.length,
      wrong: questions.filter((q) => q.wrong).length
    };
  }

  function isProjectRoute(projectId) {
    const parts = parseRoute();
    return parts[0] === 'projects' && parts[1] === projectId;
  }

  /* ------------------------------------------------------------------ */
  /* UI primitives: empty, buttons, toast, modal                         */
  /* ------------------------------------------------------------------ */

  function emptyState(iconName, title, text, action = '', compact = false) {
    return `<div class="empty ${compact ? 'compact' : ''}">
      <div class="empty-icon">${icon(iconName, 23)}</div>
      <h3>${esc(title)}</h3>
      <p>${esc(text)}</p>
      ${action ? `<div class="empty-actions">${action}</div>` : ''}
    </div>`;
  }

  function aiButton(label, onclick, options = {}) {
    const disabledByConfig = !state.settings.aiConfigured;
    const disabled = disabledByConfig || options.disabled;
    const title = disabledByConfig
      ? '请先在设置中配置 AI 服务'
      : options.title || '';
    return `<button type="button" class="btn btn-ai ${options.cls || ''}" onclick="${onclick}" ${disabled ? 'disabled' : ''} title="${esc(title)}">${icon('sparkles', 16)}<span>${esc(label)}</span></button>`;
  }

  function guardAI() {
    if (!state.settings.aiConfigured) {
      toast('请先在设置中配置 AI 服务', 'error');
      return false;
    }
    return true;
  }

  function simulate(btn, label, fn, delay = 900) {
    if (!guardAI()) return;
    if (btn) {
      btn.disabled = true;
      btn.dataset.original = btn.innerHTML;
      btn.innerHTML = `<span class="spinner"></span>${esc(translateText(label))}`;
    }
    setTimeout(() => {
      try {
        fn();
      } catch (error) {
        console.error(error);
        toast('生成失败，请重试', 'error');
      } finally {
        if (btn && document.body.contains(btn)) {
          btn.disabled = false;
          btn.innerHTML = btn.dataset.original || label;
        }
      }
    }, delay);
  }

  function toast(message, type = 'info') {
    const root = $('#toast-root');
    if (!root) return;
    const el = document.createElement('div');
    el.className = `toast toast-${type}`;
    const iconName = type === 'success' ? 'check' : type === 'error' ? 'alert' : 'info';
    const displayMessage = translateText(message);
    el.innerHTML = `${icon(iconName, 16)}<span>${esc(displayMessage)}</span>`;
    root.appendChild(el);
    setTimeout(() => {
      el.classList.add('hide');
      setTimeout(() => el.remove(), 280);
    }, 2700);
  }

  function openModal({ title, subtitle = '', body, footer = '', wide = false }) {
    const root = $('#modal-root');
    root.innerHTML = `<div class="modal-backdrop" id="modal-backdrop" onclick="App.closeModal(event)">
      <div class="modal ${wide ? 'wide' : ''}" role="dialog" aria-modal="true" onclick="event.stopPropagation()">
        <div class="modal-head">
          <div>
            <h3>${esc(title)}</h3>
            ${subtitle ? `<p>${esc(subtitle)}</p>` : ''}
          </div>
          <button type="button" class="modal-close" onclick="App.closeModal()" aria-label="关闭">${icon('x', 18)}</button>
        </div>
        <div class="modal-body">${body}</div>
        ${footer ? `<div class="modal-foot">${footer}</div>` : ''}
      </div>
    </div>`;
    translateUI(root);
    document.body.classList.add('modal-open');
  }

  function closeModal(event) {
    if (event && event.target && event.target.id !== 'modal-backdrop') return;
    const root = $('#modal-root');
    if (root) root.innerHTML = '';
    document.body.classList.remove('modal-open');
  }

  function askConfirm(title, message, fn) {
    ui.confirmFn = fn;
    openModal({
      title,
      body: `<p style="margin:0;color:var(--text-soft);line-height:1.8">${esc(message)}</p>`,
      footer: `<button type="button" class="btn btn-secondary" onclick="App.closeModal()">取消</button>
        <button type="button" class="btn btn-danger" onclick="App.runConfirm()">确认</button>`
    });
  }

  function runConfirm() {
    const fn = ui.confirmFn;
    ui.confirmFn = null;
    closeModal();
    if (fn) fn();
  }

  /* ------------------------------------------------------------------ */
  /* Mock AI content                                                     */
  /* ------------------------------------------------------------------ */

  function generateIntroDraft(project) {
    const others = state.projects.filter((p) => p.id !== project.id && p.selfIntro && p.selfIntro.final);
    const base = others.length
      ? others[0].selfIntro.final.split('\n')[0]
      : 'これまでWebアプリケーション開発を中心に、要件整理から設計・実装・運用改善まで一貫して携わってまいりました。';
    const target = project.caseInfo.title || 'ご提示いただいたポジション';
    return `${base}

${project.company.name}の「${target}」に応募させていただきました。
これまでの経験を活かし、要件整理から実装、運用改善まで一貫して貢献できると考えております。
特に、関係者との調整を重視し、限られた期間でも着実に成果を出すことを心がけています。
どうぞよろしくお願いいたします。`;
  }

  function buildIntroRewrite(project) {
    const base = project.selfIntro.final || generateIntroDraft(project);
    const reviews = state.projects
      .flatMap((p) => p.rounds.map((r) => r.review))
      .filter(Boolean);
    const feedbackLine = reviews.length
      ? '前回の面接でいただいたフィードバックを踏まえ、結論から具体的に話すことを意識しています。'
      : '';
    const target = project.caseInfo.title || 'ポジション';
    return `${base}

${feedbackLine}
${project.company.name}の「${target}」では、これまでの経験を活かし、早期に戦力として貢献したいと考えております。
具体的には、関係者との合意形成を重視しながら、開発から運用まで一貫して価値を届けてまいります。`;
  }

  function buildReverseCandidates(project) {
    const company = project.company.name;
    const title = project.caseInfo.title || 'ポジション';
    return [
      `${company}の${title}において、入社後3か月で期待される役割を教えてください。`,
      '現在のチームの開発体制と、使用している技術スタックについて教えてください。',
      '案件の意思決定プロセスはどのようになっていますか。',
      '評価制度やキャリアパスの考え方について教えてください。',
      'リモートワークや勤務時間の柔軟性について教えてください。'
    ];
  }

  function buildReverseRewrite(project, round, previous) {
    const title = project.caseInfo.title || 'ポジション';
    return [
      `前回の面接でお話しした「${title}」の業務内容について、一日の流れを具体的に教えてください。`,
      '前回のフィードバックを踏まえ、チーム内でのコミュニケーション方法について詳しく教えてください。',
      '入社後に直面しそうな課題と、その課題に対してどのように貢献できると考えていますか。',
      '今後1年間で、このポジションに求められる成果をどのように定義していますか。'
    ];
  }

  function generateReviewText(round) {
    const count = round.qa.length;
    const firstQuestion = round.qa[0] ? round.qa[0].question.slice(0, 42) : '本轮问题';
    return `【总体评价】
本轮共记录 ${count} 个问答。整体回答能够围绕问题展开，和岗位的匹配度较好，但在「结论先行」和「成果量化」上还有提升空间。

【做得好的地方】
- 能够用具体项目支撑观点，不是停留在抽象描述。
- 对「${firstQuestion}」这类问题的回答有实际动作和过程。

【需要改进】
- 回答开头可以先给结论，再展开背景，避免面试官等待太久。
- 项目成果尽量量化，例如缩短了多少时间、减少了多少返工。
- 志望动机中补充「为什么是这家公司」的固有理由。

【下一轮建议】
- 准备一个 90 秒版本的自我介绍。
- 用 STAR 结构整理 2 个团队协作案例。
- 针对本轮逆質問，准备更具体的追问。`;
  }

  function mockTranslateQuestion(text) {
    if (!text) return '';
    if (isJapanese(text)) return text;
    const rules = [
      [/自己紹介/, '自己紹介をお願いします。'],
      [/志望/, '志望動機を教えてください。'],
      [/苦労|大変|課題/, 'これまでで最も苦労した経験を教えてください。'],
      [/技術/, '得意な技術について教えてください。'],
      [/チーム/, 'チームでの役割や連携について教えてください。'],
      [/キャリア/, '今後のキャリアプランを教えてください。'],
      [/逆質問/, '逆質問はありますか？'],
      [/なぜ|理由/, 'その理由を教えてください。']
    ];
    for (const [pattern, jp] of rules) {
      if (pattern.test(text)) return jp;
    }
    return `面接官からの質問：${text}`;
  }

  function mockTranslateAnswer(text) {
    if (!text) return '';
    if (isJapanese(text)) return text;
    const rules = [
      [/自己紹介|これまで/, 'これまでWeb開発を中心に、要件定義から設計・実装・運用まで一貫して携わってまいりました。'],
      [/志望|御社/, '御社の事業内容と開発文化に魅力を感じ、ぜひ貢献したいと考えております。'],
      [/苦労|課題|大変/, '関係者間の認識を合わせることに苦労しましたが、課題を整理し、段階的に解決しました。'],
      [/チーム/, 'チーム内では、相手の意図を確認しながら建設的に議論することを心がけています。'],
      [/技術|Java|Web|クラウド/, 'これまでの開発経験で培った技術を活かし、御社の業務に貢献したいと考えております。']
    ];
    for (const [pattern, jp] of rules) {
      if (pattern.test(text)) return jp;
    }
    return 'これまでの経験を活かし、御社の業務に貢献できると考えております。';
  }

  function translateQA(qa) {
    return {
      jpQuestion: isJapanese(qa.question) ? qa.question : mockTranslateQuestion(qa.question),
      jpAnswer: isJapanese(qa.answer) ? qa.answer : mockTranslateAnswer(qa.answer)
    };
  }

  function generateMockFeedback(session) {
    const count = countAnswers(session);
    if (!count) {
      return '【总体评价】\n本次模拟面试没有作答记录。建议至少完成 1 题后再结束，这样点评会更有针对性。';
    }
    return `【总体评价】
本次模拟面试共完成 ${count} 题。回答整体能够围绕问题展开，有一定的具体经验支撑。

【做得好的地方】
- 能够把过往项目和问题联系起来。
- 回答中包含了具体的行动和过程。

【需要改进】
- 开头先给结论，再补充背景和例子。
- 志望动机需要更具体地结合公司或岗位。
- 重要成果尽量用数字说明。

【下一步建议】
- 用 30 秒版本练习「结论 → 理由 → 例子」。
- 准备一个关于团队协作的追问案例。
- 把日语表达固定成 2–3 个常用句式。`;
  }

  function generateMockReport(session) {
    const count = countAnswers(session);
    return `# 模拟面试总结报告

## 本次概况
- 形式：文字模拟面试
- 题目数：${count} 题
- 语言：日语提问 / 中文作答
- 结束方式：手动结束

## 主要收获
1. 能够说明自己的项目经验。
2. 对困难场景有一定的结构化表达。

## 下一次练习重点
1. 结论先行。
2. 志望动机的公司固有性。
3. 成果的数字表达。

## 建议练习节奏
- 下次模拟面试：完成 5 题以上。
- 结束后先自己复述一遍，再看点评。`;
  }

  function generateExplanation(question) {
    const answerIndex = 'ABCD'.indexOf(question.answer);
    const answerText = question.options[answerIndex] || '';
    return `正确答案是 ${question.answer}${answerText ? `：「${answerText}」` : ''}。\n\n${question.category ? `该题考查「${question.category}」相关知识点。` : ''}建议先明确题干条件，再逐项排除不符合的选项。`;
  }

  function mockReply(text) {
    if (/复盘|总结/.test(text)) {
      return '我可以基于当前项目的面试记录生成复盘。请到「面试记录与复盘」点击「生成复盘」，或直接告诉我你想重点分析哪一轮。';
    }
    if (/自我介绍/.test(text)) {
      return '建议把自我介绍控制在 90 秒左右：先给结论，再补一个具体项目，最后说明为什么匹配这家公司。';
    }
    if (/逆質問|逆质问/.test(text)) {
      return '逆質問可以从「入社后的角色」「团队开发体制」「评价与成长」三个方向准备，避免问官网已经写清楚的信息。';
    }
    return '已记录。你可以继续补充具体项目、数字结果或面试官的反应，我会据此整理下一轮建议。';
  }

  /* ------------------------------------------------------------------ */
  /* Router & shell                                                      */
  /* ------------------------------------------------------------------ */

  function parseRoute() {
    const raw = (location.hash || '#/projects').replace(/^#\/?/, '');
    return raw
      .split('/')
      .filter(Boolean)
      .map((part) => {
        try {
          return decodeURIComponent(part);
        } catch (error) {
          return part;
        }
      });
  }

  function navigate(path) {
    const target = path.startsWith('/') ? path : `/${path}`;
    if (location.hash === `#${target}`) {
      renderRoute();
    } else {
      location.hash = `#${target}`;
    }
    closeSidebar();
  }

  function toggleSidebar(force) {
    ui.sidebarOpen = typeof force === 'boolean' ? force : !ui.sidebarOpen;
    const sidebar = $('#sidebar');
    const scrim = $('#sidebar-scrim');
    if (sidebar) sidebar.classList.toggle('open', ui.sidebarOpen);
    if (scrim) scrim.classList.toggle('show', ui.sidebarOpen);
  }

  function closeSidebar() {
    if (!ui.sidebarOpen) return;
    ui.sidebarOpen = false;
    const sidebar = $('#sidebar');
    const scrim = $('#sidebar-scrim');
    if (sidebar) sidebar.classList.remove('open');
    if (scrim) scrim.classList.remove('show');
  }

  function renderShell() {
    const navItems = [
      ['projects', '项目', 'folder'],
      ['interviews', '模拟面试', 'mic'],
      ['bank', '题库', 'book'],
      ['qualifications', '资格记录', 'award'],
      ['settings', '设置', 'settings']
    ];

    $('#app').innerHTML = `
      <aside class="sidebar" id="sidebar">
        <div class="brand">
          <div class="brand-mark">J</div>
          <div class="brand-text">
            <strong>JobFlow</strong>
            <span>Interview OS</span>
          </div>
        </div>
        <nav class="nav">
          ${navItems
            .map(
              ([key, label, iconName]) => `<a class="nav-link" data-nav="${key}" href="#/${key}">
                ${icon(iconName, 18)}<span>${label}</span>
              </a>`
            )
            .join('')}
        </nav>
        <div class="sidebar-foot">
          <div class="demo-pill">Prototype v1.0</div>
          <div>数据保存在本地浏览器</div>
          <div>仅用于交互设计演示</div>
        </div>
      </aside>
      <div class="sidebar-scrim" id="sidebar-scrim" onclick="App.toggleSidebar(false)"></div>
      <div class="main">
        <header class="topbar">
          <button type="button" class="icon-btn menu-btn" onclick="App.toggleSidebar()" aria-label="打开菜单">${icon('menu', 20)}</button>
          <div class="page-heading">
            <div class="eyebrow" id="page-eyebrow">JobFlow</div>
            <h1 id="page-title">项目</h1>
          </div>
          <div class="top-actions">
            <button type="button" class="lang-btn" id="lang-toggle" onclick="App.toggleLanguage()" title="切换界面语言" aria-label="切换界面语言">
              ${icon('globe', 15)}<span id="lang-label">日本語</span>
            </button>
            <span class="ai-chip off" id="ai-chip"><span class="dot"></span>AI 状态</span>
          </div>
        </header>
        <main id="content" class="content"></main>
      </div>`;
    updateLanguageButton();
    translateUI($('#app'));
  }

  function updateNav(active) {
    $$('.nav-link').forEach((link) => {
      link.classList.toggle('active', link.dataset.nav === active);
    });
  }

  function updateTopbar(title, eyebrow) {
    const titleEl = $('#page-title');
    const eyebrowEl = $('#page-eyebrow');
    const displayTitle = translateText(title);
    const displayEyebrow = translateText(eyebrow);
    if (titleEl) titleEl.textContent = displayTitle;
    if (eyebrowEl) eyebrowEl.textContent = displayEyebrow;
    document.title = `JobFlow · ${displayTitle}`;
  }

  function updateAIStatus() {
    const chip = $('#ai-chip');
    if (!chip) return;
    const on = !!state.settings.aiConfigured;
    const onText = isJa() ? 'AI 接続済み' : 'AI 已连接';
    const offText = isJa() ? 'AI 未設定' : 'AI 未配置';
    chip.className = `ai-chip ${on ? 'on' : 'off'}`;
    chip.innerHTML = `<span class="dot"></span>${on ? onText : offText}`;
  }

  function renderRoute() {
    const parts = parseRoute();
    const first = parts[0] || 'projects';
    let html = '';
    let title = '项目';
    let eyebrow = '工作台';
    let active = first;

    try {
      if (first === 'projects') {
        active = 'projects';
        if (!parts[1]) {
          html = viewProjects();
          title = '项目';
          eyebrow = '工作台';
        } else if (parts[1] === 'new') {
          html = viewProjectForm();
          title = '新建项目';
          eyebrow = '项目';
        } else {
          const project = getProject(parts[1]);
          if (!project) {
            html = viewNotFound('项目不存在', '返回项目列表重新选择。');
            title = '未找到项目';
            eyebrow = '项目';
          } else if (parts[2] === 'edit') {
            html = viewProjectForm(project.id);
            title = '编辑项目';
            eyebrow = projectTitle(project);
          } else if (parts[2] === 'rounds') {
            if (parts[3]) {
              const round = getRound(project, parts[3]);
              if (!round) {
                html = viewNotFound('轮次不存在', '返回轮次列表重新选择。');
                title = '未找到轮次';
                eyebrow = projectTitle(project);
              } else {
                html = viewRound(project, round, parts[4] || 'reverse');
                title = round.name;
                eyebrow = `${project.company.name} / ${t('面试轮次')}`;
              }
            } else {
              html = viewProject(project, 'rounds');
              title = project.company.name;
              eyebrow = '面试轮次';
            }
          } else if (parts[2] === 'intro') {
            html = viewProject(project, 'intro');
            title = projectTitle(project);
            eyebrow = '自我介绍';
          } else if (parts[2] === 'chat') {
            html = viewProject(project, 'chat');
            title = projectTitle(project);
            eyebrow = 'AI 对话';
          } else {
            html = viewProject(project, 'overview');
            title = projectTitle(project);
            eyebrow = '项目详情';
          }
        }
      } else if (first === 'interviews') {
        active = 'interviews';
        if (!parts[1]) {
          html = viewInterviews();
          title = '模拟面试';
          eyebrow = '练习';
        } else {
          const session = getSession(parts[1]);
          if (!session) {
            html = viewNotFound('模拟面试不存在', '返回模拟面试列表重新开始。');
            title = '未找到模拟面试';
            eyebrow = '练习';
          } else {
            html = viewInterviewSession(session);
            title = '模拟面试';
            eyebrow = session.status === 'active' ? '进行中' : '结果';
          }
        }
      } else if (first === 'bank') {
        active = 'bank';
        if (!parts[1]) {
          html = viewBank();
          title = '题库';
          eyebrow = '学习';
        } else if (parts[1] === 'import') {
          html = viewImport();
          title = '导入题目';
          eyebrow = '题库';
        } else if (parts[1] === 'setup') {
          html = viewSetup(parts[2]);
          title = EXAMS[parts[2]] ? EXAMS[parts[2]].name : '练习设置';
          eyebrow = '题库';
        } else if (parts[1] === 'practice') {
          html = viewPractice();
          title = '练习';
          eyebrow = '题库';
        } else if (parts[1] === 'wrong') {
          html = viewWrong(parts[2]);
          title = '错题本';
          eyebrow = EXAMS[parts[2]] ? EXAMS[parts[2]].name : '题库';
        } else {
          html = viewBank();
          title = '题库';
          eyebrow = '学习';
        }
      } else if (first === 'qualifications') {
        active = 'qualifications';
        html = viewQualifications();
        title = '资格记录';
        eyebrow = '职业规划';
      } else if (first === 'settings') {
        active = 'settings';
        html = viewSettings();
        title = '设置';
        eyebrow = '系统';
      } else {
        active = 'projects';
        html = viewProjects();
        title = '项目';
        eyebrow = '工作台';
      }
    } catch (error) {
      console.error(error);
      html = viewNotFound('页面加载失败', '原型内部出现错误，请返回项目列表重试。');
      title = '出错了';
      eyebrow = 'JobFlow';
    }

    const content = $('#content');
    if (content) content.innerHTML = html;
    updateNav(active);
    updateTopbar(title, eyebrow);
    updateAIStatus();
    translateUI(content);
    postRender();
  }

  function postRender() {
    requestAnimationFrame(() => {
      const log = $('#chat-log');
      if (log) log.scrollTop = log.scrollHeight;
    });
  }

  function viewNotFound(title, text) {
    return `<div class="empty" style="margin-top:40px">
      <div class="empty-icon">${icon('alert', 23)}</div>
      <h3>${esc(title)}</h3>
      <p>${esc(text)}</p>
      <button type="button" class="btn btn-primary" onclick="App.navigate('/projects')">返回项目列表</button>
    </div>`;
  }

  /* ------------------------------------------------------------------ */
  /* Views: project list / form / detail                                 */
  /* ------------------------------------------------------------------ */

  function viewProjects() {
    return `<div class="page-lead">
      <div>
        <h2>项目</h2>
        <p class="muted">按公司 / 案件整理材料、面试记录和 AI 复盘。</p>
      </div>
      <button type="button" class="btn btn-primary" onclick="App.navigate('/projects/new')">${icon('plus', 16)}新建项目</button>
    </div>
    <div class="filter-bar">
      <div class="search-wrap">
        ${icon('search', 16)}
        <input id="project-search" class="input search-input" placeholder="搜索公司、案件或岗位..." value="${esc(ui.projectSearch)}" oninput="App.filterProjects()">
      </div>
      <select id="project-type" class="select" onchange="App.filterProjects()">
        <option value="all" ${ui.projectType === 'all' ? 'selected' : ''}>全部类型</option>
        <option value="company" ${ui.projectType === 'company' ? 'selected' : ''}>公司面试</option>
        <option value="case" ${ui.projectType === 'case' ? 'selected' : ''}>案件面试</option>
      </select>
      <button type="button" class="btn btn-ghost" onclick="App.clearFilters()">清空</button>
    </div>
    <div id="project-list">${renderProjectList(filteredProjects())}</div>`;
  }

  function filteredProjects() {
    const keyword = ui.projectSearch.trim().toLowerCase();
    return state.projects
      .filter((project) => {
        const haystack = [
          project.company.name,
          project.company.nature,
          project.caseInfo.title,
          project.caseInfo.description
        ]
          .join(' ')
          .toLowerCase();
        const matchesKeyword = !keyword || haystack.includes(keyword);
        const matchesType = ui.projectType === 'all' || project.type === ui.projectType;
        return matchesKeyword && matchesType;
      })
      .sort((a, b) => String(b.updatedAt || '').localeCompare(String(a.updatedAt || '')));
  }

  function renderProjectList(projects) {
    if (!projects.length) {
      if (!state.projects.length) {
        return emptyState(
          'folder',
          '还没有项目',
          '新建一个项目，开始整理公司、案件、材料和面试记录。',
          `<button type="button" class="btn btn-primary" onclick="App.navigate('/projects/new')">${icon('plus', 16)}新建项目</button>`
        );
      }
      return emptyState('search', '没有符合条件的项目', '换一个关键词或清空筛选试试。');
    }
    return `<div class="project-grid">${projects.map(projectCard).join('')}</div>`;
  }

  function projectCard(project) {
    const introBadge = project.selfIntro.pending
      ? badge('待采纳初稿', 'ai')
      : project.selfIntro.final
        ? badge('已有自我介绍', 'success')
        : badge('无自我介绍', 'neutral');
    return `<a class="project-card" href="#/projects/${project.id}">
      <div class="project-card-top">
        ${typeBadge(project)}
        <span class="muted small">${t('{n} / 3 轮', { n: project.rounds.length })}</span>
      </div>
      <h3>${esc(project.company.name)}</h3>
      <p class="muted">${esc(projectSubtitle(project))}</p>
      <div class="project-meta">
        <span>${icon('building', 14)}${esc(project.company.nature || '未填写公司性质')}</span>
        <span>${icon('clock', 14)}${esc(project.updatedAt || '')}</span>
      </div>
      <div class="project-foot">
        <span>${introBadge}</span>
        <span class="link">打开 ${icon('chevron-right', 14)}</span>
      </div>
    </a>`;
  }

  function blankProject() {
    return {
      type: 'company',
      company: { name: '', nature: '', address: '', scope: '' },
      caseInfo: { title: '', description: '' }
    };
  }

  function viewProjectForm(projectId) {
    const isEdit = !!projectId;
    const project = isEdit ? getProject(projectId) : blankProject();
    if (!project) return viewNotFound('项目不存在', '返回项目列表重新选择。');

    return `<div class="page-lead">
      <div>
        <button type="button" class="back-link" onclick="App.navigate('${isEdit ? `/projects/${project.id}` : '/projects'}')">${icon('arrow-left', 15)}返回</button>
        <h2>${isEdit ? '编辑项目' : '新建项目'}</h2>
        <p class="muted">${isEdit ? '修改项目信息不会清空已有的自我介绍、轮次和复盘。' : '创建后会自动生成一份自我介绍初稿；首个项目请手动填写。'}</p>
      </div>
    </div>
    <form onsubmit="event.preventDefault(); App.saveProject('${isEdit ? project.id : ''}')">
      <div class="card card-pad">
        <div class="section-head"><h3>项目类型</h3><span class="muted small">决定客户公司与案件信息的填写方式</span></div>
        <div class="type-choice">
          <label class="type-option ${project.type === 'company' ? 'selected' : ''}">
            <input type="radio" name="project-type" value="company" ${project.type === 'company' ? 'checked' : ''} onchange="App.syncProjectType()">
            <div><strong>公司面试</strong><span>转职或公司面试；公司信息填目标公司。</span></div>
          </label>
          <label class="type-option ${project.type === 'case' ? 'selected' : ''}">
            <input type="radio" name="project-type" value="case" ${project.type === 'case' ? 'checked' : ''} onchange="App.syncProjectType()">
            <div><strong>案件面试</strong><span>客户案件面试；案件信息用于 AI 生成逆質問。</span></div>
          </label>
        </div>
      </div>
      <div class="card card-pad mt">
        <div class="section-head"><h3>客户公司信息</h3><span class="muted small">面试你的公司</span></div>
        <div class="form-grid">
          <div class="field">
            <label class="label" for="company-name">公司名称 <span class="req">*</span></label>
            <input id="company-name" class="input" value="${esc(project.company.name)}" placeholder="例：株式会社サンプルテック">
          </div>
          <div class="field">
            <label class="label" for="company-nature">公司性质</label>
            <input id="company-nature" class="input" value="${esc(project.company.nature)}" placeholder="例：自社開発 / SES / 受託開発">
          </div>
          <div class="field">
            <label class="label" for="company-address">公司地址</label>
            <input id="company-address" class="input" value="${esc(project.company.address)}" placeholder="例：東京都渋谷区...">
          </div>
          <div class="field">
            <label class="label" for="company-scope">业务范围</label>
            <input id="company-scope" class="input" value="${esc(project.company.scope)}" placeholder="例：Webサービス・業務システムの開発">
          </div>
        </div>
      </div>
      <div class="card card-pad mt" id="case-section">
        <div class="section-head"><h3>案件 / 岗位信息</h3><span class="muted small" id="case-hint">${project.type === 'case' ? '案件型项目：名称和介绍必填' : '公司型项目：案件信息可留空'}</span></div>
        <div class="form-grid">
          <div class="field full">
            <label class="label" for="case-title">案件 / 岗位名称</label>
            <input id="case-title" class="input" value="${esc(project.caseInfo.title)}" placeholder="例：Javaエンジニア / 基幹システム刷新">
          </div>
          <div class="field full">
            <label class="label" for="case-desc">案件详情 / 岗位介绍</label>
            <textarea id="case-desc" class="textarea" placeholder="工作内容、技术栈、团队体制、面试关注点等">${esc(project.caseInfo.description)}</textarea>
            <p class="hint">这段内容会作为 AI 生成逆質問和复盘的上下文。</p>
          </div>
        </div>
      </div>
      <div class="form-actions">
        <button type="submit" class="btn btn-primary">${isEdit ? '保存修改' : '创建项目'}</button>
        <button type="button" class="btn btn-secondary" onclick="App.navigate('${isEdit ? `/projects/${project.id}` : '/projects'}')">取消</button>
      </div>
    </form>`;
  }

  function viewProject(project, activeTab) {
    const tabs = [
      ['overview', '概览', null, ''],
      ['intro', '自我介绍', project.selfIntro.pending ? 1 : null, ''],
      ['rounds', '面试轮次', project.rounds.length, ''],
      ['chat', 'AI 对话', project.aiChat.length, '']
    ];
    const tabHtml = tabs
      .map(([key, label, count]) => {
        const href = key === 'overview'
          ? `#/projects/${project.id}`
          : `#/projects/${project.id}/${key}`;
        return `<a class="tab ${activeTab === key ? 'active' : ''}" href="${href}">${label}${count != null ? `<span class="count">${count}</span>` : ''}</a>`;
      })
      .join('');

    let body = '';
    if (activeTab === 'intro') body = introBody(project);
    else if (activeTab === 'rounds') body = roundsBody(project);
    else if (activeTab === 'chat') body = chatBody(project);
    else body = projectOverview(project);

    return `<div class="project-hero">
      <div class="hero-main">
        <div class="hero-tags">${typeBadge(project)}${badge(t('{n} / 3 轮', { n: project.rounds.length }), 'neutral')}</div>
        <h2>${esc(project.company.name)}</h2>
        <p>${esc(projectSubtitle(project))} · ${esc(project.company.nature || '未填写公司性质')}</p>
      </div>
      <div class="hero-actions">
        <button type="button" class="btn btn-ghost-light" onclick="App.navigate('/projects/${project.id}/edit')">${icon('edit', 16)}编辑项目</button>
        <button type="button" class="btn btn-light" onclick="App.openRoundModal('${project.id}')">${icon('plus', 16)}添加轮次</button>
      </div>
    </div>
    <div class="tabs">${tabHtml}</div>
    ${body}`;
  }

  function projectOverview(project) {
    const introStatus = project.selfIntro.pending
      ? badge('待采纳初稿', 'ai')
      : project.selfIntro.final
        ? badge('已有最终版', 'success')
        : badge('未填写', 'neutral');
    const lastChat = project.aiChat[project.aiChat.length - 1];

    return `<div class="grid-2">
      <div class="card card-pad">
        <div class="section-head"><h3>客户公司</h3><span class="muted small">${esc(project.company.nature || '—')}</span></div>
        <dl class="info-list">
          <div class="info-row"><dt>公司名称</dt><dd>${esc(project.company.name)}</dd></div>
          <div class="info-row"><dt>公司性质</dt><dd>${esc(project.company.nature || '—')}</dd></div>
          <div class="info-row"><dt>公司地址</dt><dd>${esc(project.company.address || '—')}</dd></div>
          <div class="info-row"><dt>业务范围</dt><dd>${esc(project.company.scope || '—')}</dd></div>
        </dl>
      </div>
      <div class="card card-pad">
        <div class="section-head"><h3>案件 / 岗位</h3>${project.caseInfo.title ? badge('已填写', 'success') : badge('可留空', 'neutral')}</div>
        <dl class="info-list">
          <div class="info-row"><dt>名称</dt><dd>${esc(project.caseInfo.title || '—')}</dd></div>
          <div class="info-row"><dt>详情</dt><dd>${esc(project.caseInfo.description || '—')}</dd></div>
        </dl>
      </div>
    </div>
    <div class="card card-pad mt">
      <div class="section-head">
        <h3>面试轮次</h3>
        ${project.rounds.length < 3
          ? `<button type="button" class="btn btn-sm btn-secondary" onclick="App.openRoundModal('${project.id}')">${icon('plus', 14)}添加轮次</button>`
          : badge('已达上限', 'neutral')}
      </div>
      ${project.rounds.length
        ? `<div class="round-list">${project.rounds.map((round, index) => roundRow(project, round, index)).join('')}</div>`
        : emptyState(
            'clock',
            '还没有面试轮次',
            '添加第一轮面试，开始整理逆質問和面试记录。',
            `<button type="button" class="btn btn-primary btn-sm" onclick="App.openRoundModal('${project.id}')">${icon('plus', 14)}添加第一轮</button>`,
            true
          )}
    </div>
    <div class="grid-2 mt">
      <div class="card card-pad">
        <div class="section-head"><h3>自我介绍</h3>${introStatus}</div>
        <p class="muted small" style="margin:0 0 14px">${project.selfIntro.final ? '已有最终版；改写会生成待采纳版本。' : '首个项目可手动填写；新项目会自动生成初稿。'}</p>
        <a class="btn btn-secondary btn-sm" href="#/projects/${project.id}/intro">查看自我介绍</a>
      </div>
      <div class="card card-pad">
        <div class="section-head"><h3>AI 对话</h3>${badge(project.aiChat.length ? t('{n} 条', { n: project.aiChat.length }) : t('空'), 'neutral')}</div>
        <p class="muted small" ${lastChat ? 'data-no-i18n' : ''} style="margin:0 0 14px">${lastChat ? esc(lastChat.content.slice(0, 64)) : '复盘、改写、逆質問生成都会记录在这里。'}</p>
        <a class="btn btn-secondary btn-sm" href="#/projects/${project.id}/chat">打开对话</a>
      </div>
    </div>`;
  }

  function roundRow(project, round, index) {
    const status = roundStatus(round);
    return `<div class="round-row">
      <div class="round-index">${String(index + 1).padStart(2, '0')}</div>
      <div class="round-main">
        <strong>${esc(round.name)}</strong>
        <span>${esc(round.date)} · ${t('{n} 分钟', { n: round.duration })} · ${t('逆質問 {n} 条', { n: round.reverseQuestions.length })}</span>
      </div>
      ${badge(status.label, status.tone)}
      <div class="row-actions">
        <a class="btn btn-sm btn-secondary" href="#/projects/${project.id}/rounds/${round.id}/reverse">逆質問</a>
        <a class="btn btn-sm btn-secondary" href="#/projects/${project.id}/rounds/${round.id}/interview">面试记录</a>
        <button type="button" class="icon-btn" onclick="App.openRoundModal('${project.id}','${round.id}')" title="编辑轮次">${icon('edit', 16)}</button>
        <button type="button" class="icon-btn danger" onclick="App.deleteRound('${project.id}','${round.id}')" title="删除轮次">${icon('trash', 16)}</button>
      </div>
    </div>`;
  }

  function introBody(project) {
    const pending = project.selfIntro.pending;
    let pendingHtml = '';
    if (pending) {
      if (pending.generating) {
        pendingHtml = `<div class="pending-card mt">
          <div class="section-head"><h3>待采纳版本</h3>${badge('生成中', 'ai')}</div>
          <div class="callout callout-ai"><span class="spinner dark"></span><span>AI 正在根据历史项目生成自我介绍初稿…</span></div>
          <div class="skeleton mt" style="height:74px"></div>
        </div>`;
      } else {
        pendingHtml = `<div class="pending-card mt">
          <div class="section-head"><h3>待采纳版本</h3>${badge('待采纳', 'ai')}</div>
          <textarea id="intro-pending" class="textarea large">${esc(pending.text)}</textarea>
          <div class="form-actions">
            <button type="button" class="btn btn-secondary" onclick="App.savePending('${project.id}')">保存修改</button>
            <button type="button" class="btn btn-primary" onclick="App.adoptPending('${project.id}')">采纳</button>
            <button type="button" class="btn btn-ghost" onclick="App.discardPending('${project.id}')">丢弃</button>
          </div>
        </div>`;
      }
    }

    return `<div class="card card-pad">
      <div class="section-head"><h3>最终版</h3>${project.selfIntro.final ? badge('已保存', 'success') : badge('未填写', 'neutral')}</div>
      <textarea id="intro-final" class="textarea xl" placeholder="在这里填写或粘贴自我介绍…">${esc(project.selfIntro.final)}</textarea>
      <div class="form-actions">
        <button type="button" class="btn btn-primary" onclick="App.saveIntroFinal('${project.id}')">保存最终版</button>
        ${project.selfIntro.final ? aiButton('生成改写版本', `App.generateIntroRewrite('${project.id}', this)`) : ''}
      </div>
      <p class="hint">只保留最终版；采纳待采纳版本后，旧版不会保留。AI 改写会参考全部历史自我介绍、历史复盘和历史 AI 对话。</p>
    </div>
    ${pendingHtml}
    ${!project.selfIntro.final && !pending ? `<div class="callout callout-info mt">${icon('info', 17)}<span>首个项目请手动填写；新建项目时系统会自动生成一份待采纳初稿。</span></div>` : ''}
    <div class="card card-pad mt">
      <div class="section-head">
        <h3>Word 附件</h3>
        <label class="btn btn-secondary btn-sm" for="intro-file">${icon('upload', 14)}上传 Word</label>
      </div>
      <input id="intro-file" type="file" class="hidden" accept=".doc,.docx" onchange="App.handleAttachment(event,'${project.id}')">
      <p class="hint" style="margin-top:0">附件仅留存，不解析；AI 使用上方文本内容。</p>
      ${project.selfIntro.attachments.length
        ? `<div class="attachment-list">${project.selfIntro.attachments
            .map(
              (file, index) => `<div class="attachment-row">
                <div class="attachment-icon">${icon('file', 16)}</div>
                <span class="name">${esc(file.name)}</span>
                <button type="button" class="icon-btn danger" onclick="App.removeAttachment('${project.id}',${index})" title="删除附件">${icon('trash', 15)}</button>
              </div>`
            )
            .join('')}</div>`
        : `<p class="muted small" style="margin:0">还没有附件。</p>`}
    </div>`;
  }

  function roundsBody(project) {
    return `<div class="card card-pad">
      <div class="section-head">
        <div><h3>面试轮次</h3><p class="section-sub">最多 3 轮；每位面试官 / 每轮独立记录。</p></div>
        ${project.rounds.length < 3
          ? `<button type="button" class="btn btn-sm btn-primary" onclick="App.openRoundModal('${project.id}')">${icon('plus', 14)}添加轮次</button>`
          : badge('已达上限', 'neutral')}
      </div>
      ${project.rounds.length
        ? `<div class="round-list">${project.rounds.map((round, index) => roundRow(project, round, index)).join('')}</div>`
        : emptyState(
            'clock',
            '还没有面试轮次',
            '添加第一轮面试，开始整理逆質問和面试记录。',
            `<button type="button" class="btn btn-primary btn-sm" onclick="App.openRoundModal('${project.id}')">${icon('plus', 14)}添加第一轮</button>`
          )}
    </div>`;
  }

  function chatBody(project) {
    const busy = ui.chatBusy === project.id;
    const canChat = state.settings.aiConfigured && !busy;
    const messages = project.aiChat || [];
    return `<div class="chat-shell">
      <div class="chat-log" id="chat-log">
        ${messages.length
          ? messages.map(chatMessage).join('')
          : emptyState('message', '还没有 AI 对话', '复盘、改写、逆質問生成都会记录在这里；也可以直接在下方提问。', '', true)}
        ${busy ? typingBubble() : ''}
      </div>
      <div class="chat-input">
        <textarea id="chat-input" class="textarea" placeholder="${state.settings.aiConfigured ? '输入你想问 AI 的内容…（Enter 发送，Shift + Enter 换行）' : '请先在设置中配置 AI 服务'}" ${canChat ? '' : 'disabled'} onkeydown="App.chatKeydown(event,'${project.id}')"></textarea>
        <button type="button" class="btn btn-primary" onclick="App.sendChat('${project.id}')" ${canChat ? '' : 'disabled'}>发送</button>
      </div>
    </div>
    <p class="hint">只保存问答主体；不保存外部链接、系统提示词或调用参数。这条对话会作为项目内复盘和改写的上下文。</p>`;
  }

  function chatMessage(message) {
    const isAI = message.role === 'ai';
    return `<div class="message ${isAI ? 'ai' : 'user'}">
      <div class="avatar">${isAI ? 'AI' : '你'}</div>
      <div class="bubble-wrap">
        <div class="bubble">${esc(message.content)}</div>
        <div class="bubble-meta">
          ${message.type ? `<span class="badge badge-neutral tiny">${esc(message.type)}</span>` : ''}
          <span>${esc(message.at || '')}</span>
        </div>
      </div>
    </div>`;
  }

  function typingBubble() {
    return `<div class="message ai">
      <div class="avatar">AI</div>
      <div class="bubble-wrap"><div class="bubble typing"><span></span><span></span><span></span></div></div>
    </div>`;
  }

  /* ------------------------------------------------------------------ */
  /* Views: rounds, reverse questions, interview review                  */
  /* ------------------------------------------------------------------ */

  function viewRound(project, round, activeTab) {
    const status = roundStatus(round);
    return `<button type="button" class="back-link" onclick="App.navigate('/projects/${project.id}/rounds')">${icon('arrow-left', 15)}返回轮次</button>
    <div class="page-lead">
      <div>
        <div class="status-line">${badge(round.name, 'neutral')}${badge(status.label, status.tone)}</div>
        <h2>${esc(round.name)}</h2>
        <p class="muted">${esc(round.date)} · ${t('{n} 分钟', { n: round.duration })} · ${esc(project.company.name)}</p>
      </div>
      <button type="button" class="btn btn-secondary" onclick="App.openRoundModal('${project.id}','${round.id}')">${icon('edit', 15)}编辑轮次</button>
    </div>
    <div class="tabs">
      <a class="tab ${activeTab === 'reverse' ? 'active' : ''}" href="#/projects/${project.id}/rounds/${round.id}/reverse">逆質問</a>
      <a class="tab ${activeTab === 'interview' ? 'active' : ''}" href="#/projects/${project.id}/rounds/${round.id}/interview">面试记录与复盘</a>
    </div>
    ${activeTab === 'interview' ? interviewBody(project, round) : reverseBody(project, round)}`;
  }

  function reverseBody(project, round) {
    const roundIndex = project.rounds.findIndex((r) => r.id === round.id);
    const previous = roundIndex > 0 ? project.rounds[roundIndex - 1] : null;
    const previousRounds = roundIndex > 0 ? project.rounds.slice(0, roundIndex) : [];
    const canFirst = !!(project.caseInfo.title && project.caseInfo.description);
    const canRewrite = !!(previous && previous.review);
    const candidatesActive = ui.reverseCandidates && ui.reverseTarget && ui.reverseTarget.projectId === project.id && ui.reverseTarget.roundId === round.id;

    return `<div class="card card-pad">
      <div class="section-head"><h3>本轮逆質問</h3>${badge(t('{n} 条', { n: round.reverseQuestions.length }), 'neutral')}</div>
      ${round.reverseQuestions.length
        ? `<div class="reverse-list" id="reverse-list">${round.reverseQuestions
            .map(
              (item, index) => `<div class="reverse-item">
                <div class="reverse-index">${index + 1}</div>
                <textarea class="textarea" data-rq-id="${item.id}" placeholder="写给面试官的逆質問…">${esc(item.text)}</textarea>
                <button type="button" class="icon-btn danger" onclick="App.deleteReverse('${project.id}','${round.id}','${item.id}')" title="删除">${icon('trash', 15)}</button>
              </div>`
            )
            .join('')}</div>`
        : emptyState('message', '本轮还没有逆質問', '第一轮可以由 AI 生成候选，也可以手动添加。', '', true)}
      <div class="form-actions">
        <button type="button" class="btn btn-secondary" onclick="App.addReverse('${project.id}','${round.id}')">${icon('plus', 15)}手动添加</button>
        <button type="button" class="btn btn-primary" onclick="App.saveReverse('${project.id}','${round.id}')">保存本轮</button>
      </div>
    </div>
    ${roundIndex === 0
      ? `<div class="card card-pad mt">
          <div class="section-head"><h3>AI 生成候选</h3>${canFirst ? badge('可用', 'success') : badge('缺少案件信息', 'warn')}</div>
          <p class="hint" style="margin-top:0">根据客户公司、案件信息和岗位介绍生成候选；你可以从中挑选几条加入本轮。</p>
          ${!canFirst ? `<div class="callout callout-warn mt">${icon('alert', 17)}<span>请先在「编辑项目」中补充案件 / 岗位名称和介绍，才能生成候选。</span></div>` : ''}
          <div class="form-actions">${aiButton('生成候选', `App.generateReverseCandidates('${project.id}','${round.id}', this)`, { disabled: !canFirst })}</div>
          ${candidatesActive ? renderCandidates(project.id, round.id) : ''}
        </div>`
      : `<div class="card card-pad mt">
          <div class="section-head"><h3>基于上一轮复盘改写</h3>${canRewrite ? badge('可用', 'success') : badge('缺少上一轮复盘', 'warn')}</div>
          ${previous
            ? `<div class="history-block"><strong>${esc(previous.name)} · ${t('复盘摘要')}</strong><p class="muted small" style="margin:0;white-space:pre-wrap">${esc(previous.review ? previous.review.slice(0, 220) : t('上一轮还没有复盘。'))}</p></div>`
            : ''}
          ${!canRewrite ? `<div class="callout callout-warn mt">${icon('alert', 17)}<span>需要先在上一轮完成 AI 复盘，才能基于复盘改写逆質問。</span></div>` : ''}
          <div class="form-actions">${aiButton('生成改写版本', `App.rewriteReverse('${project.id}','${round.id}', this)`, { disabled: !canRewrite })}</div>
        </div>`}
    ${previousRounds.length
      ? `<div class="card card-pad mt">
          <div class="section-head"><h3>历史版本</h3><span class="muted small">只读</span></div>
          <div class="history-list">${previousRounds
            .map(
              (item, index) => `<div class="history-block">
                <strong>${esc(item.name)}${item.review ? ` · ${t('已复盘')}` : ''}</strong>
                ${item.reverseQuestions.length
                  ? `<ul>${item.reverseQuestions.map((rq) => `<li>${esc(rq.text)}</li>`).join('')}</ul>`
                  : `<p class="muted small" style="margin:0">${t('没有记录逆質問。')}</p>`}
              </div>`
            )
            .join('')}</div>
        </div>`
      : ''}`;
  }

  function renderCandidates(projectId, roundId) {
    return `<div class="candidate-list mt">
      ${ui.reverseCandidates
        .map(
          (text, index) => `<label class="candidate-item">
            <input type="checkbox" name="candidate" value="${esc(text)}" ${index < 2 ? 'checked' : ''}>
            <span class="candidate-text">${esc(text)}</span>
          </label>`
        )
        .join('')}
    </div>
    <div class="form-actions">
      <button type="button" class="btn btn-primary" onclick="App.addSelectedCandidates('${projectId}','${roundId}')">加入本轮</button>
      <button type="button" class="btn btn-ghost" onclick="App.clearCandidates()">取消</button>
    </div>`;
  }

  function interviewBody(project, round) {
    const hasQa = round.qa.length > 0;
    const hasTranslations = round.qa.some((qa) => qa.jpQuestion || qa.jpAnswer);
    return `<div class="card card-pad">
      <div class="section-head"><h3>面试问答</h3><span class="muted small">用中文记录面试官问题与自己的回答</span></div>
      ${hasQa
        ? round.qa.map((qa, index) => qaEditor(qa, index, project.id, round.id)).join('')
        : emptyState('message', '还没有问答记录', '面试结束后，把面试官的问题和自己的回答记下来。', '', true)}
      <div class="form-actions">
        <button type="button" class="btn btn-secondary" onclick="App.addQA('${project.id}','${round.id}')">${icon('plus', 15)}添加问答</button>
        <button type="button" class="btn btn-primary" onclick="App.saveQA('${project.id}','${round.id}')">保存问答</button>
      </div>
    </div>
    <div class="card card-pad mt">
      <div class="section-head"><h3>AI 复盘</h3>${round.reviewAt ? `<span class="muted small">${esc(round.reviewAt)}</span>` : ''}</div>
      <p class="hint" style="margin-top:0">输入：本轮问答 + 项目 AI 对话 + 本轮逆質問 + 公司/案件信息。复盘不评价日语。</p>
      <textarea id="round-review" class="textarea large" placeholder="生成后的复盘会出现在这里，也可以手动补充…">${esc(round.review)}</textarea>
      <div class="form-actions">
        ${aiButton(round.review ? '重新生成复盘' : '生成复盘', `App.generateReview('${project.id}','${round.id}', this)`, { disabled: !hasQa })}
        <button type="button" class="btn btn-secondary" onclick="App.saveReview('${project.id}','${round.id}')">保存复盘</button>
      </div>
      ${!hasQa ? `<p class="hint">先添加至少一条问答，才能生成复盘。</p>` : ''}
    </div>
    <div class="card card-pad mt">
      <div class="section-head"><h3>日语翻译</h3><span class="muted small">问题 + 回答</span></div>
      <p class="hint" style="margin-top:0">手动按钮触发；重新翻译会覆盖已有日语内容。翻译结果可编辑保存。</p>
      ${hasQa
        ? `<div class="translation-list">${round.qa
            .map(
              (qa, index) => `<div class="translation-item">
                <div class="translation-q">Q${index + 1} · ${esc(qa.question.slice(0, 48))}</div>
                <label class="qa-label">日语问题</label>
                <textarea class="textarea" data-jp-q="${qa.id}">${esc(qa.jpQuestion)}</textarea>
                <label class="qa-label">日语回答</label>
                <textarea class="textarea" data-jp-a="${qa.id}">${esc(qa.jpAnswer)}</textarea>
              </div>`
            )
            .join('')}</div>`
        : `<p class="muted small" style="margin:0">添加问答后即可翻译。</p>`}
      <div class="form-actions">
        ${aiButton(hasTranslations ? '重新翻译本轮问答' : '翻译本轮问答', `App.translateRound('${project.id}','${round.id}', this)`, { disabled: !hasQa })}
        <button type="button" class="btn btn-secondary" onclick="App.saveTranslation('${project.id}','${round.id}')">保存翻译</button>
      </div>
    </div>`;
  }

  function qaEditor(qa, index, projectId, roundId) {
    return `<div class="qa-card">
      <div class="qa-head">
        <span class="qa-index">Q${index + 1}</span>
        <button type="button" class="icon-btn danger" onclick="App.deleteQA('${projectId}','${roundId}','${qa.id}')" title="删除问答">${icon('trash', 15)}</button>
      </div>
      <label class="qa-label">面试官问题</label>
      <textarea class="textarea" data-qa-q="${qa.id}" placeholder="面试官问了什么？">${esc(qa.question)}</textarea>
      <label class="qa-label">我的回答</label>
      <textarea class="textarea" data-qa-a="${qa.id}" placeholder="你当时怎么回答的？">${esc(qa.answer)}</textarea>
    </div>`;
  }

  /* ------------------------------------------------------------------ */
  /* Views: mock interview                                               */
  /* ------------------------------------------------------------------ */

  function viewInterviews() {
    return `<div class="page-lead">
      <div>
        <h2>模拟面试</h2>
        <p class="muted">AI 日语提问，你用中文作答；逐题进行，随时结束。</p>
      </div>
      ${aiButton('开始模拟面试', 'App.startMockInterview(this)')}
    </div>
    <div class="callout callout-ai">
      ${icon('sparkles', 17)}
      <span>模拟面试独立于项目：系统会自动汇总全部历史复盘作为上下文，不要求选择项目。结束后生成点评与总结报告。</span>
    </div>
    <div class="card card-pad mt">
      <div class="section-head"><h3>历史记录</h3><span class="muted small">${t('{n} 场', { n: state.interviews.length })}</span></div>
      ${state.interviews.length
        ? `<div class="session-list">${state.interviews
            .map(
              (session) => `<a class="session-row" href="#/interviews/${session.id}">
                <div class="session-icon">${icon('mic', 19)}</div>
                <div class="session-main">
                  <strong>${session.status === 'active' ? t('进行中的模拟面试') : `${t('模拟面试')} · ${esc(session.startedAt.slice(0, 10))}`}</strong>
                  <span>${esc(session.startedAt)} · ${t('已答 {n} 题', { n: countAnswers(session) })}</span>
                </div>
                ${session.status === 'active' ? badge('进行中', 'warn') : badge('已结束', 'success')}
                <span class="link">${session.status === 'active' ? '继续' : '查看结果'} ${icon('chevron-right', 14)}</span>
              </a>`
            )
            .join('')}</div>`
        : emptyState('mic', '还没有模拟面试', '开始一场文字模拟面试，练习日语问答和回答结构。', '', true)}
    </div>`;
  }

  function viewInterviewSession(session) {
    if (session.status === 'active') return mockActiveView(session);
    return mockResultView(session);
  }

  function mockActiveView(session) {
    const busy = ui.mockBusy === session.id;
    const canSend = state.settings.aiConfigured && !busy;
    const answered = countAnswers(session);
    return `<button type="button" class="back-link" onclick="App.navigate('/interviews')">${icon('arrow-left', 15)}返回列表</button>
    <div class="page-lead">
      <div>
        <div class="status-line">${badge('进行中', 'warn')}<span class="muted small">${t('已答 {n} 题', { n: answered })}</span></div>
        <h2>模拟面试</h2>
        <p class="muted">日语提问 · 中文作答 · 可随时结束</p>
      </div>
      <button type="button" class="btn btn-danger" onclick="App.endMockInterview('${session.id}')">结束面试</button>
    </div>
    <div class="chat-shell">
      <div class="chat-log" id="chat-log">
        ${session.messages.map(mockMessage).join('')}
        ${busy ? typingBubble() : ''}
      </div>
      <div class="chat-input">
        <textarea id="mock-answer" class="textarea" placeholder="${state.settings.aiConfigured ? '用中文回答，Enter 发送…' : '请先在设置中配置 AI 服务'}" ${canSend ? '' : 'disabled'} onkeydown="App.mockKeydown(event,'${session.id}')"></textarea>
        <button type="button" class="btn btn-primary" onclick="App.sendMockAnswer('${session.id}')" ${canSend ? '' : 'disabled'}>发送回答</button>
      </div>
    </div>
    <p class="hint">不设固定题数；结束后由 AI 生成点评与总结报告。翻译在结果页手动触发。</p>`;
  }

  function mockMessage(message) {
    const isAI = message.role === 'ai';
    return `<div class="message ${isAI ? 'ai' : 'user'}">
      <div class="avatar">${isAI ? '面接' : '你'}</div>
      <div class="bubble-wrap">
        <div class="bubble">${esc(message.text)}</div>
        <div class="bubble-meta">${isAI ? '面接官 · 日本語' : '你的回答 · 中文'}</div>
      </div>
    </div>`;
  }

  function mockResultView(session) {
    const pairs = pairMessages(session);
    const answered = countAnswers(session);
    const hasTranslations = session.messages.some((m) => m.role === 'user' && m.jpAnswer);
    return `<button type="button" class="back-link" onclick="App.navigate('/interviews')">${icon('arrow-left', 15)}返回列表</button>
    <div class="page-lead">
      <div>
        <div class="status-line">${badge('已结束', 'success')}<span class="muted small">${esc(session.startedAt)}</span></div>
        <h2>模拟面试结果</h2>
        <p class="muted">${t('已答 {n} 题 · 问题、回答、点评与报告都保存在本地', { n: answered })}</p>
      </div>
      <button type="button" class="btn btn-secondary" onclick="App.navigate('/interviews')">返回列表</button>
    </div>
    <div class="grid-3">
      <div class="card card-pad"><div class="muted small">已答题数</div><div style="font-size:24px;font-weight:700;letter-spacing:-0.03em">${t('{n} 题', { n: answered })}</div></div>
      <div class="card card-pad"><div class="muted small">开始时间</div><div style="font-size:14px;font-weight:600;margin-top:5px">${esc(session.startedAt)}</div></div>
      <div class="card card-pad"><div class="muted small">结束时间</div><div style="font-size:14px;font-weight:600;margin-top:5px">${esc(session.endedAt || '—')}</div></div>
    </div>
    <div class="card card-pad mt">
      <div class="section-head">
        <div><h3>问答与日语翻译</h3><p class="section-sub">日语问题保留原文；中文回答可翻译为日语后编辑。</p></div>
        ${aiButton(hasTranslations ? '重新翻译问答' : '翻译问答', `App.translateMock('${session.id}', this)`, { disabled: !pairs.some((p) => p.a) })}
      </div>
      ${pairs.length
        ? pairs
            .map(
              (pair, index) => `<div class="qa-card">
                <div class="qa-head"><span class="qa-index">Q${index + 1}</span></div>
                <p class="jp-text">${esc(pair.q.text)}</p>
                <div class="qa-label">你的回答（中文）</div>
                <p class="answer-text">${esc(pair.a ? pair.a.text : '（未回答）')}</p>
                <div class="qa-label">日语翻译</div>
                <textarea class="textarea" data-jp-answer="${pair.aIndex == null ? '' : pair.aIndex}" ${pair.a ? '' : 'disabled'} placeholder="点击「翻译问答」生成，或手动填写…">${esc(pair.a ? pair.a.jpAnswer : '')}</textarea>
              </div>`
            )
            .join('')
        : emptyState('message', '本次没有问答记录', '你可以在进行中的模拟面试里至少回答一题。', '', true)}
      <div class="form-actions">
        <button type="button" class="btn btn-primary" onclick="App.saveMockResult('${session.id}')">保存全部</button>
      </div>
    </div>
    <div class="grid-2 mt">
      <div class="card card-pad">
        <div class="section-head"><h3>点评</h3><span class="muted small">自由文本</span></div>
        <textarea id="mock-feedback" class="textarea large">${esc(session.feedback)}</textarea>
        <div class="form-actions"><button type="button" class="btn btn-secondary" onclick="App.saveMockResult('${session.id}')">保存点评</button></div>
      </div>
      <div class="card card-pad">
        <div class="section-head"><h3>总结报告</h3><span class="muted small">自由文本</span></div>
        <textarea id="mock-report" class="textarea large">${esc(session.report)}</textarea>
        <div class="form-actions"><button type="button" class="btn btn-secondary" onclick="App.saveMockResult('${session.id}')">保存报告</button></div>
      </div>
    </div>`;
  }

  /* ------------------------------------------------------------------ */
  /* Views: question bank                                                */
  /* ------------------------------------------------------------------ */

  function viewBank() {
    return `<div class="page-lead">
      <div>
        <h2>题库</h2>
        <p class="muted">五个资格的选择题练习；题目由外部脚本导入。</p>
      </div>
      <button type="button" class="btn btn-primary" onclick="App.navigate('/bank/import')">${icon('upload', 16)}导入题目</button>
    </div>
    <div class="exam-grid">
      ${Object.values(EXAMS)
        .map((exam) => {
          const stats = examStats(exam.key);
          const iconClass =
            exam.key === 'fe' ? 'sky'
              : exam.key === 'toeic' ? 'amber'
                : exam.key === 'spi' ? 'violet'
                  : exam.key === 'jlpt_n1' ? 'emerald' : '';
          return `<div class="exam-card">
            <div class="exam-icon ${iconClass}">${icon('book', 21)}</div>
            <h3>${esc(exam.name)}</h3>
            <p>${esc(exam.desc)} · ${t('仅单选题')}</p>
            <div class="exam-stats">
              <span><strong>${stats.total}</strong> ${t('题')}</span>
              <span><strong>${stats.wrong}</strong> ${t('错题')}</span>
            </div>
            <div class="exam-actions">
              ${stats.total
                ? `<a class="btn btn-primary btn-sm" href="#/bank/setup/${exam.key}">开始练习</a>`
                : `<button type="button" class="btn btn-primary btn-sm" disabled>开始练习</button>`}
              <a class="btn btn-secondary btn-sm" href="#/bank/wrong/${exam.key}">错题本</a>
            </div>
          </div>`;
        })
        .join('')}
    </div>
    <div class="callout callout-info mt">
      ${icon('info', 17)}
      <span>题库只支持单选题；不做听力、论述题和错题分布图表。知识点字段来自导入数据，没有知识点时只提供随机练习。</span>
    </div>`;
  }

  function viewImport() {
    const fields = [
      ['exam', '是', '応用情報技術者 / 基本情報技術者 / TOEIC / SPI / JLPT N1'],
      ['question_text', '是', '题干'],
      ['option_a ~ option_d', '是', '四个选项'],
      ['answer', '是', 'A / B / C / D'],
      ['section', '否', '午前、Reading Part 5 等'],
      ['year', '否', '年度 / 回'],
      ['question_no', '否', '原题号'],
      ['category', '否', '知识点；有则支持按知识点练习'],
      ['explanation', '否', '解析；没有则由 AI 解析按钮生成'],
      ['image_urls', '否', '题目图片 URL 的 JSON 数组；题干/选项用 {{fig:N}} 引用'],
      ['source_url', '否', '来源'],
      ['external_id', '否', '源站题目 ID，用于去重'],
      ['passage_key', '否', '题组标识；同一 exam + passage_key 共用材料'],
      ['passage_text', '否', '共用材料文本；可用 {{fig:N}} 引用材料图片'],
      ['passage_image_urls', '否', '材料图片 URL 的 JSON 数组；同组必须一致']
    ];
    return `<button type="button" class="back-link" onclick="App.navigate('/bank')">${icon('arrow-left', 15)}返回题库</button>
    <div class="page-lead">
      <div><h2>导入题目</h2><p class="muted">导入爬虫脚本输出的 CSV；系统本身不内置爬取功能。</p></div>
    </div>
    <div class="grid-2">
      <div class="card card-pad">
        <div class="section-head"><h3>CSV 格式</h3><span class="muted small">UTF-8</span></div>
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>字段</th><th>必填</th><th>说明</th></tr></thead>
            <tbody>${fields.map(([field, required, desc]) => `<tr><td><code>${esc(field)}</code></td><td>${esc(required)}</td><td>${esc(desc)}</td></tr>`).join('')}</tbody>
          </table>
        </div>
        <p class="hint">${t('有 external_id 时按 exam + external_id 判重，默认跳过重复。同一 passage_key 的材料必须一致，缺失或不一致时整组失败。')}</p>
      </div>
      <div class="card card-pad">
        <div class="upload-box">
          <div class="upload-icon">${icon('upload', 22)}</div>
          <h3>选择 CSV 文件</h3>
          <p>一行一道题；必填字段缺失的行会失败并显示原因。</p>
          <input id="csv-file" type="file" class="hidden" accept=".csv" onchange="App.updateFileName(this)">
          <div class="upload-actions">
            <label class="btn btn-secondary" for="csv-file">${icon('file', 15)}选择文件</label>
            <button type="button" class="btn btn-primary" onclick="App.importCSV(this)">开始导入</button>
          </div>
          <span id="csv-file-name" class="file-name">未选择文件</span>
        </div>
        <div class="form-actions">
          <button type="button" class="btn btn-ghost" onclick="App.downloadTemplate()">${icon('download', 15)}下载 CSV 模板</button>
        </div>
      </div>
    </div>
    <div id="import-result">${importResultHTML(ui.importResult)}</div>`;
  }

  function importResultHTML(result) {
    if (!result) return '';
    return `<div class="card card-pad mt">
      <div class="section-head"><h3>导入结果</h3>${badge(result.failed ? '部分失败' : '成功', result.failed ? 'warn' : 'success')}</div>
      <div class="stat-row">
        <div class="stat"><strong>${result.total}</strong><span>总行数</span></div>
        <div class="stat success"><strong>${result.success}</strong><span>导入成功</span></div>
        <div class="stat danger"><strong>${result.failed}</strong><span>失败</span></div>
      </div>
      ${result.skipped ? `<p class="hint">${t('跳过重复：{n} 条', { n: result.skipped })}</p>` : ''}
      ${result.errors.length
        ? `<div class="table-wrap mt">
            <table class="table">
              <thead><tr><th>行号</th><th>原因</th></tr></thead>
              <tbody>${result.errors.map((error) => `<tr><td>${error.row}</td><td>${esc(error.reason)}</td></tr>`).join('')}</tbody>
            </table>
          </div>`
        : `<div class="callout callout-ai mt">${icon('check', 17)}<span>全部导入完成。可以返回题库开始练习。</span></div>`}
    </div>`;
  }

  function viewSetup(examKey) {
    const exam = EXAMS[examKey];
    if (!exam) return viewNotFound('资格不存在', '返回题库重新选择。');
    const questions = examQuestions(examKey);
    const categories = examCategories(examKey);
    if (!questions.length) {
      return `<button type="button" class="back-link" onclick="App.navigate('/bank')">${icon('arrow-left', 15)}返回题库</button>
      ${emptyState(
        'book',
        t('{name} 还没有题目', { name: exam.name }),
        '先导入 CSV 题目，再开始练习。',
        `<button type="button" class="btn btn-primary" onclick="App.navigate('/bank/import')">${icon('upload', 15)}导入题目</button>`
      )}`;
    }
    return `<button type="button" class="back-link" onclick="App.navigate('/bank')">${icon('arrow-left', 15)}返回题库</button>
    <div class="page-lead">
      <div><h2>${esc(exam.name)}</h2><p class="muted">${t('{n} 题 · 仅单选题 · 不做计时考试', { n: questions.length })}</p></div>
    </div>
    <div class="card card-pad" style="max-width:680px">
      <div class="section-head"><h3>练习模式</h3><span class="muted small">随机顺序为默认</span></div>
      <label class="radio-card">
        <input type="radio" name="practice-mode" value="random" checked onchange="App.toggleCategoryField()">
        <div><strong>随机顺序</strong><span>打乱全部题目，逐题作答。</span></div>
      </label>
      <label class="radio-card ${categories.length ? '' : 'disabled'}">
        <input type="radio" name="practice-mode" value="category" ${categories.length ? '' : 'disabled'} onchange="App.toggleCategoryField()">
        <div><strong>按知识点</strong><span>${categories.length ? '选择一个知识点，集中练习。' : '当前题目没有知识点字段。'}</span></div>
      </label>
      <div class="field hidden mt" id="category-field">
        <label class="label" for="practice-category">知识点</label>
        <select id="practice-category" class="select">
          ${categories.map((category) => `<option value="${esc(category)}">${esc(category)}</option>`).join('')}
        </select>
      </div>
      <div class="form-actions">
        <button type="button" class="btn btn-primary" onclick="App.startPractice('${examKey}')">${icon('play', 15)}开始练习</button>
      </div>
      <p class="hint">题数不固定，练完所选范围或手动结束；没有错题分布分析。</p>
    </div>`;
  }

  function viewPractice() {
    const practice = ui.practice;
    if (!practice || !practice.ids.length) {
      return `<button type="button" class="back-link" onclick="App.navigate('/bank')">${icon('arrow-left', 15)}返回题库</button>
      ${emptyState('target', '还没有开始练习', '从题库选择资格和练习模式。', `<button type="button" class="btn btn-primary" onclick="App.navigate('/bank')">返回题库</button>`)}`;
    }
    const exam = EXAMS[practice.exam];
    if (practice.finished) {
      const wrong = practice.answered - practice.correct;
      return `<div class="card practice-summary">
        <div class="summary-icon">${icon('check', 27)}</div>
        <h2>练习完成</h2>
        <p>${esc(exam.name)} · ${t('已完成 {answered} / {total} 题', { answered: practice.answered, total: practice.ids.length })}</p>
        <div class="summary-stats">
          <div class="summary-stat"><strong>${practice.answered}</strong><span>已作答</span></div>
          <div class="summary-stat"><strong style="color:var(--success)">${practice.correct}</strong><span>正确</span></div>
          <div class="summary-stat"><strong style="color:var(--danger)">${wrong}</strong><span>错误</span></div>
        </div>
        <div class="form-actions" style="justify-content:center">
          <button type="button" class="btn btn-primary" onclick="App.navigate('/bank')">返回题库</button>
          <button type="button" class="btn btn-secondary" onclick="App.navigate('/bank/wrong/${practice.exam}')">查看错题本</button>
        </div>
      </div>`;
    }
    const question = state.questions.find((q) => q.id === practice.ids[practice.index]);
    if (!question) {
      return emptyState('alert', '题目不存在', '题目可能已被移除，返回题库重新开始。', `<button type="button" class="btn btn-primary" onclick="App.navigate('/bank')">返回题库</button>`);
    }
    const selected = practice.selected;
    const isCorrect = selected === question.answer;
    const progress = Math.round(((practice.index + (practice.submitted ? 1 : 0)) / practice.ids.length) * 100);
    const optionsHtml = question.options
      .map((option, index) => {
        const letter = 'ABCD'[index];
        const cls = practice.submitted
          ? letter === question.answer
            ? 'correct'
            : letter === selected
              ? 'wrong'
              : ''
          : '';
        return `<label class="option ${cls}">
          <input type="radio" name="practice-option" value="${letter}" ${selected === letter ? 'checked' : ''} ${practice.submitted ? 'disabled' : ''}>
          <span class="option-letter">${letter}</span>
          <span class="option-text">${esc(option)}</span>
        </label>`;
      })
      .join('');

    return `<button type="button" class="back-link" onclick="App.endPractice()">${icon('arrow-left', 15)}退出练习</button>
    <div class="practice-head">
      <div>
        <div class="status-line">${badge(exam.short, 'neutral')}${badge(question.category || '未分类', 'neutral')}${practice.mode === 'wrong' ? badge('错题重做', 'warn') : ''}</div>
        <h2 style="margin:7px 0 0;font-size:22px;letter-spacing:-0.03em">${esc(exam.name)}</h2>
      </div>
      <button type="button" class="btn btn-secondary btn-sm" onclick="App.endPractice()">结束练习</button>
    </div>
    <div class="practice-progress">
      <div class="progress"><span style="width:${progress}%"></span></div>
      <span class="num">${practice.index + 1} / ${practice.ids.length}</span>
    </div>
    <div class="card question-card mt">
      <div class="status-line">${badge(question.section || exam.short, 'neutral')}${question.year ? badge(question.year, 'neutral') : ''}</div>
      ${question.passage
        ? `<div class="passage-block">
            <div class="passage-label">${t('共用材料')}</div>
            <div class="passage-text">${esc(question.passage.text)}</div>
          </div>`
        : ''}
      <div class="question-stem">${esc(question.text)}</div>
      <div class="option-list">${optionsHtml}</div>
      ${practice.submitted
        ? `<div class="result-banner ${isCorrect ? 'ok' : 'bad'}">${icon(isCorrect ? 'check' : 'x', 17)}<span>${isCorrect ? t('回答正确') : t('回答错误，正确答案是 {answer}', { answer: question.answer })}</span></div>
          <div class="explanation">
            <h4>解析</h4>
            ${question.explanation ? `<p>${esc(question.explanation)}</p>` : ''}
            ${!question.explanation && !question.aiExplanation
              ? `<p>这道题暂时没有解析。</p><div class="form-actions" style="margin-top:8px">${aiButton('AI 解析', `App.aiExplainPractice('${question.id}', this)`)}</div>`
              : ''}
            ${question.aiExplanation
              ? `<div class="callout callout-ai ${question.explanation ? 'mt' : ''}">${icon('sparkles', 17)}<span>${esc(question.aiExplanation)}</span></div>`
              : ''}
          </div>
          <div class="form-actions">
            <button type="button" class="btn btn-primary" onclick="App.nextPractice()">${practice.index + 1 >= practice.ids.length ? '查看结果' : '下一题'}</button>
          </div>`
        : `<div class="form-actions">
            <button type="button" class="btn btn-primary" onclick="App.submitPractice()">提交答案</button>
          </div>`}
    </div>`;
  }

  function viewWrong(examKey) {
    const exam = EXAMS[examKey];
    if (!exam) return viewNotFound('资格不存在', '返回题库重新选择。');
    const wrongQuestions = state.questions.filter((q) => q.exam === examKey && q.wrong);
    return `<button type="button" class="back-link" onclick="App.navigate('/bank')">${icon('arrow-left', 15)}返回题库</button>
    <div class="page-lead">
      <div><h2>${t('错题本')} · ${esc(exam.name)}</h2><p class="muted">${t('{n} 道错题 · 答对后仍保留，可手动移除', { n: wrongQuestions.length })}</p></div>
      ${wrongQuestions.length ? `<button type="button" class="btn btn-primary" onclick="App.startWrongPractice('${examKey}')">${icon('play', 15)}重做全部</button>` : ''}
    </div>
    ${wrongQuestions.length
      ? `<div>${wrongQuestions
          .map(
            (q) => `<div class="qa-card">
              <div class="qa-head">
                <span class="qa-index">${esc(q.category || '未分类')}</span>
                <div class="row-actions">
                  <button type="button" class="btn btn-sm btn-secondary" onclick="App.startSinglePractice('${q.id}')">重做本题</button>
                  <button type="button" class="btn btn-sm btn-ghost" onclick="App.removeWrong('${q.id}')">移除</button>
                </div>
              </div>
              ${q.passage
                ? `<details class="passage-details">
                    <summary>${t('共用材料')}</summary>
                    <div class="passage-text">${esc(q.passage.text)}</div>
                  </details>`
                : ''}
              <p class="jp-text" style="margin:0">${esc(q.text)}</p>
            </div>`
          )
          .join('')}</div>`
      : emptyState('award', '没有错题', '练习中答错的题会自动进入这里。', `<button type="button" class="btn btn-primary" onclick="App.navigate('/bank')">去题库</button>`)}`;
  }

  /* ------------------------------------------------------------------ */
  /* Views: qualifications & settings                                    */
  /* ------------------------------------------------------------------ */

  function viewQualifications() {
    return `<div class="page-lead">
      <div><h2>资格记录</h2><p class="muted">记录已取得的资格；资格推荐放到后续扩展。</p></div>
      <button type="button" class="btn btn-primary" onclick="App.openQualificationModal()">${icon('plus', 16)}新增资格</button>
    </div>
    ${state.qualifications.length
      ? `<div class="table-wrap">
          <table class="table">
            <thead><tr><th>资格名</th><th>取得日</th><th>分数 / 结果</th><th style="width:130px">操作</th></tr></thead>
            <tbody>${state.qualifications
              .map(
                (qual) => `<tr>
                  <td><strong>${esc(qual.name)}</strong></td>
                  <td>${esc(qual.date)}</td>
                  <td>${esc(qual.score || '—')}</td>
                  <td><div class="actions">
                    <button type="button" class="icon-btn" onclick="App.openQualificationModal('${qual.id}')" title="编辑">${icon('edit', 15)}</button>
                    <button type="button" class="icon-btn danger" onclick="App.deleteQualification('${qual.id}')" title="删除">${icon('trash', 15)}</button>
                  </div></td>
                </tr>`
              )
              .join('')}</tbody>
          </table>
        </div>`
      : emptyState(
          'award',
          '还没有资格记录',
          '记录资格名、取得日和分数。后续可扩展「下一个资格推荐」。',
          `<button type="button" class="btn btn-primary" onclick="App.openQualificationModal()">${icon('plus', 15)}新增资格</button>`
        )}`;
  }

  function viewSettings() {
    const settings = state.settings;
    return `<div class="page-lead">
      <div><h2>设置</h2><p class="muted">配置外部 AI 服务；未配置时全站 AI 按钮禁用。</p></div>
    </div>
    <div class="settings-grid">
      <div class="card card-pad">
        <div class="section-head"><h3>AI 服务连接</h3>${badge(settings.aiConfigured ? '已启用' : '未启用', settings.aiConfigured ? 'success' : 'danger')}</div>
        <div class="connection-status ${settings.aiConfigured ? '' : 'off'}"><span class="dot"></span><span>${settings.aiConfigured ? 'AI 服务已连接（原型模拟）' : 'AI 服务未连接'}</span></div>
        <label class="check-row">
          <input id="ai-enabled" type="checkbox" ${settings.aiConfigured ? 'checked' : ''}>
          <div><strong>启用 AI 服务</strong><span>关闭后，复盘、改写、翻译、模拟面试、AI 解析等按钮都会禁用。</span></div>
        </label>
        <div class="field mt">
          <label class="label" for="ai-endpoint">服务地址</label>
          <input id="ai-endpoint" class="input" value="${esc(settings.endpoint)}" placeholder="https://...">
        </div>
        <div class="form-grid">
          <div class="field">
            <label class="label" for="ai-key">API Key</label>
            <input id="ai-key" class="input" type="password" value="${esc(settings.apiKey)}" placeholder="sk-...">
          </div>
          <div class="field">
            <label class="label" for="ai-model">模型</label>
            <input id="ai-model" class="input" value="${esc(settings.model)}" placeholder="gpt-4o-mini">
          </div>
        </div>
        <div class="form-actions">
          <button type="button" class="btn btn-primary" onclick="App.saveSettings()">保存设置</button>
          <button type="button" class="btn btn-secondary" onclick="App.testAIConnection(this)">测试连接</button>
        </div>
        <p class="hint">原型不发送真实请求；测试连接为交互模拟。</p>
      </div>
      <div>
        <div class="card card-pad">
          <div class="section-head"><h3>数据</h3></div>
          <p class="muted small" style="margin:0 0 14px">数据保存在本地浏览器；没有登录、导出和备份。</p>
          <button type="button" class="btn btn-secondary" onclick="App.resetDemo()">${icon('refresh', 15)}重置演示数据</button>
        </div>
        <div class="card card-pad mt">
          <div class="section-head"><h3>关于</h3><span class="muted small">v1.0</span></div>
          <p class="muted small" style="margin:0 0 8px">JobFlow 页面交互原型。</p>
          <p class="muted small" style="margin:0">仅用于交互设计演示，不包含后端、真实 AI 调用或数据持久化服务。</p>
        </div>
      </div>
    </div>`;
  }

  /* ------------------------------------------------------------------ */
  /* Actions: projects & rounds                                          */
  /* ------------------------------------------------------------------ */

  function saveProject(projectId) {
    const type = document.querySelector('input[name="project-type"]:checked')?.value;
    const company = {
      name: val('company-name').trim(),
      nature: val('company-nature').trim(),
      address: val('company-address').trim(),
      scope: val('company-scope').trim()
    };
    const caseInfo = {
      title: val('case-title').trim(),
      description: val('case-desc').trim()
    };

    if (!type) {
      toast('请选择项目类型', 'error');
      return;
    }
    if (!company.name) {
      toast('请填写公司名称', 'error');
      return;
    }
    if (type === 'case' && (!caseInfo.title || !caseInfo.description)) {
      toast('案件型项目需要填写案件/岗位名称和介绍', 'error');
      return;
    }

    if (projectId) {
      const project = getProject(projectId);
      if (!project) {
        toast('项目不存在', 'error');
        return;
      }
      project.type = type;
      project.company = company;
      project.caseInfo = caseInfo;
      project.updatedAt = now();
      saveState();
      toast('项目已更新', 'success');
      navigate(`/projects/${project.id}`);
      return;
    }

    const isFirstProject = state.projects.length === 0;
    const willGenerateDraft = state.settings.aiConfigured && !isFirstProject;
    const project = {
      id: uid('p'),
      type,
      company,
      caseInfo,
      selfIntro: {
        final: '',
        pending: willGenerateDraft
          ? { text: '', generating: true, createdAt: now() }
          : null,
        attachments: []
      },
      aiChat: [],
      rounds: [],
      updatedAt: now()
    };
    state.projects.unshift(project);
    saveState();

    if (willGenerateDraft) {
      toast('项目已创建，正在生成自我介绍初稿', 'success');
    } else if (isFirstProject) {
      toast('项目已创建，请手动填写自我介绍', 'info');
    } else {
      toast('项目已创建。AI 未配置，未生成初稿', 'info');
    }
    navigate(`/projects/${project.id}`);

    if (willGenerateDraft) {
      setTimeout(() => finishDraftGeneration(project.id), 1100);
    }
  }

  function finishDraftGeneration(projectId) {
    const project = getProject(projectId);
    if (!project || !project.selfIntro.pending || !project.selfIntro.pending.generating) return;
    const text = generateIntroDraft(project);
    project.selfIntro.pending = { text, generating: false, createdAt: now() };
    logAI(project, '改写', '生成新项目的自我介绍初稿。', text);
    project.updatedAt = now();
    saveState();
    toast('自我介绍初稿已生成', 'success');
    if (isProjectRoute(projectId)) renderRoute();
  }

  function syncProjectType() {
    const selected = document.querySelector('input[name="project-type"]:checked');
    $$('.type-option').forEach((label) => {
      const input = label.querySelector('input');
      label.classList.toggle('selected', !!input && input.checked);
    });
    const hint = $('#case-hint');
    if (hint && selected) {
      hint.textContent = selected.value === 'case'
        ? '案件型项目：名称和介绍必填'
        : '公司型项目：案件信息可留空';
    }
  }

  function openRoundModal(projectId, roundId) {
    const project = getProject(projectId);
    if (!project) return;
    const round = roundId ? getRound(project, roundId) : null;
    if (!round && project.rounds.length >= 3) {
      toast('最多只能添加 3 轮面试', 'error');
      return;
    }
    const defaultNames = isJa() ? ['第1回', '第2回', '第3回'] : ['第一轮', '第二轮', '第三轮'];
    const defaultName = defaultNames[project.rounds.length]
      || (isJa() ? `第${project.rounds.length + 1}回` : `第${project.rounds.length + 1}轮`);
    openModal({
      title: round ? '编辑轮次' : '添加轮次',
      subtitle: round ? '修改轮次信息不会删除已有的逆質問和复盘。' : '公司面试最多按 3 轮准备。',
      body: `<div class="field">
          <label class="label" for="round-name">轮次名称 <span class="req">*</span></label>
          <input id="round-name" class="input" value="${esc(round ? round.name : defaultName)}">
        </div>
        <div class="form-grid">
          <div class="field">
            <label class="label" for="round-date">面试日期 <span class="req">*</span></label>
            <input id="round-date" type="date" class="input" value="${esc(round ? round.date : todayISO())}">
          </div>
          <div class="field">
            <label class="label" for="round-duration">计划时长（分钟） <span class="req">*</span></label>
            <input id="round-duration" type="number" min="1" class="input" value="${round ? round.duration : 45}">
          </div>
        </div>`,
      footer: `<button type="button" class="btn btn-secondary" onclick="App.closeModal()">取消</button>
        <button type="button" class="btn btn-primary" onclick="App.saveRound('${projectId}','${roundId || ''}')">保存</button>`
    });
  }

  function saveRound(projectId, roundId) {
    const project = getProject(projectId);
    if (!project) return;
    const name = val('round-name').trim();
    const date = val('round-date');
    const duration = Number(val('round-duration'));

    if (!name) {
      toast('请填写轮次名称', 'error');
      return;
    }
    if (!date) {
      toast('请选择面试日期', 'error');
      return;
    }
    if (!duration || duration < 1) {
      toast('请填写有效的计划时长', 'error');
      return;
    }

    if (roundId) {
      const round = getRound(project, roundId);
      if (!round) return;
      round.name = name;
      round.date = date;
      round.duration = duration;
    } else {
      if (project.rounds.length >= 3) {
        toast('最多只能添加 3 轮面试', 'error');
        return;
      }
      project.rounds.push({
        id: uid('r'),
        name,
        date,
        duration,
        reverseQuestions: [],
        qa: [],
        review: '',
        reviewAt: ''
      });
    }
    project.updatedAt = now();
    saveState();
    closeModal();
    toast(roundId ? '轮次已更新' : '轮次已添加', 'success');
    renderRoute();
  }

  function deleteRound(projectId, roundId) {
    const project = getProject(projectId);
    if (!project) return;
    askConfirm('删除轮次', '删除后，这一轮的逆質問、问答和复盘都会一并删除。确定继续吗？', () => {
      project.rounds = project.rounds.filter((round) => round.id !== roundId);
      project.updatedAt = now();
      saveState();
      toast('轮次已删除', 'success');
      navigate(`/projects/${project.id}/rounds`);
    });
  }

  /* ------------------------------------------------------------------ */
  /* Actions: self intro                                                 */
  /* ------------------------------------------------------------------ */

  function saveIntroFinal(projectId) {
    const project = getProject(projectId);
    if (!project) return;
    project.selfIntro.final = val('intro-final');
    project.updatedAt = now();
    saveState();
    toast('自我介绍已保存', 'success');
    renderRoute();
  }

  function savePending(projectId) {
    const project = getProject(projectId);
    if (!project || !project.selfIntro.pending) return;
    project.selfIntro.pending.text = val('intro-pending');
    project.updatedAt = now();
    saveState();
    toast('待采纳版本已保存', 'success');
    renderRoute();
  }

  function adoptPending(projectId) {
    const project = getProject(projectId);
    if (!project || !project.selfIntro.pending) return;
    const pendingEditor = $('#intro-pending');
    if (pendingEditor) project.selfIntro.pending.text = pendingEditor.value;
    askConfirm('采纳新版本', '采纳后将替换最终版，旧版本不会保留。确定继续吗？', () => {
      project.selfIntro.final = project.selfIntro.pending.text;
      project.selfIntro.pending = null;
      project.updatedAt = now();
      saveState();
      toast('已采纳，最终版已更新', 'success');
      renderRoute();
    });
  }

  function discardPending(projectId) {
    const project = getProject(projectId);
    if (!project || !project.selfIntro.pending) return;
    askConfirm('丢弃待采纳版本', '丢弃后不会影响当前最终版。确定继续吗？', () => {
      project.selfIntro.pending = null;
      project.updatedAt = now();
      saveState();
      toast('已丢弃待采纳版本', 'success');
      renderRoute();
    });
  }

  function generateIntroRewrite(projectId, btn) {
    const project = getProject(projectId);
    if (!project) return;
    const finalEditor = $('#intro-final');
    if (finalEditor) project.selfIntro.final = finalEditor.value;
    if (!project.selfIntro.final) {
      toast('请先保存最终版，再生成改写版本', 'error');
      return;
    }
    const run = () => simulate(btn, '生成改写版本…', () => {
      const text = buildIntroRewrite(project);
      project.selfIntro.pending = { text, generating: false, createdAt: now() };
      logAI(project, '改写', '基于历史自我介绍、复盘和 AI 对话生成改写版本。', text);
      project.updatedAt = now();
      saveState();
      toast('已生成待采纳版本', 'success');
      renderRoute();
    });
    if (project.selfIntro.pending) {
      askConfirm('覆盖待采纳版本', '当前已有待采纳版本，继续生成会覆盖它。确定继续吗？', run);
    } else {
      run();
    }
  }

  function handleAttachment(event, projectId) {
    const project = getProject(projectId);
    const file = event.target.files && event.target.files[0];
    if (!project || !file) return;
    project.selfIntro.attachments.push({ name: file.name });
    project.updatedAt = now();
    saveState();
    event.target.value = '';
    toast('附件已添加（仅留存）', 'success');
    renderRoute();
  }

  function removeAttachment(projectId, index) {
    const project = getProject(projectId);
    if (!project) return;
    askConfirm('删除附件', '只会删除附件记录，不影响自我介绍正文。确定继续吗？', () => {
      project.selfIntro.attachments.splice(index, 1);
      project.updatedAt = now();
      saveState();
      toast('附件已删除', 'success');
      renderRoute();
    });
  }

  /* ------------------------------------------------------------------ */
  /* Actions: reverse questions                                          */
  /* ------------------------------------------------------------------ */

  function addReverse(projectId, roundId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    round.reverseQuestions.push({ id: uid('rq'), text: '' });
    project.updatedAt = now();
    saveState();
    renderRoute();
  }

  function deleteReverse(projectId, roundId, reverseId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    askConfirm('删除逆質問', '确定删除这条逆質問吗？', () => {
      round.reverseQuestions = round.reverseQuestions.filter((item) => item.id !== reverseId);
      project.updatedAt = now();
      saveState();
      toast('逆質問已删除', 'success');
      renderRoute();
    });
  }

  function saveReverse(projectId, roundId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    $$('#reverse-list textarea[data-rq-id]').forEach((textarea) => {
      const item = round.reverseQuestions.find((rq) => rq.id === textarea.dataset.rqId);
      if (item) item.text = textarea.value;
    });
    project.updatedAt = now();
    saveState();
    toast('逆質問已保存', 'success');
    renderRoute();
  }

  function generateReverseCandidates(projectId, roundId, btn) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!project || !round) return;
    if (!project.caseInfo.title || !project.caseInfo.description) {
      toast('请先补充案件信息和岗位介绍', 'error');
      return;
    }
    simulate(btn, '生成候选中…', () => {
      ui.reverseCandidates = buildReverseCandidates(project);
      ui.reverseTarget = { projectId, roundId };
      logAI(project, '逆質問', `为「${round.name}」生成逆質問候选。`, ui.reverseCandidates.join('\n'));
      saveState();
      renderRoute();
    });
  }

  function addSelectedCandidates(projectId, roundId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    const selected = $$('input[name="candidate"]:checked').map((input) => input.value);
    if (!selected.length) {
      toast('请至少选择一条候选', 'error');
      return;
    }
    selected.forEach((text) => {
      round.reverseQuestions.push({ id: uid('rq'), text });
    });
    ui.reverseCandidates = null;
    ui.reverseTarget = null;
    project.updatedAt = now();
    saveState();
    toast(t('已加入 {n} 条逆質問', { n: selected.length }), 'success');
    renderRoute();
  }

  function clearCandidates() {
    ui.reverseCandidates = null;
    ui.reverseTarget = null;
    renderRoute();
  }

  function rewriteReverse(projectId, roundId, btn) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!project || !round) return;
    const index = project.rounds.findIndex((item) => item.id === roundId);
    const previous = index > 0 ? project.rounds[index - 1] : null;
    if (!previous || !previous.review) {
      toast('需要上一轮复盘才能改写', 'error');
      return;
    }
    const run = () => simulate(btn, '基于复盘改写中…', () => {
      const texts = buildReverseRewrite(project, round, previous);
      round.reverseQuestions = texts.map((text) => ({ id: uid('rq'), text }));
      logAI(project, '逆質問', `基于「${previous.name}」的复盘改写「${round.name}」的逆質問。`, texts.join('\n'));
      project.updatedAt = now();
      saveState();
      toast('已生成新的逆質問版本', 'success');
      renderRoute();
    });
    if (round.reverseQuestions.length) {
      askConfirm('覆盖本轮逆質問', '当前轮已有逆質問，继续会替换为本轮新版本。上一轮历史不受影响。', run);
    } else {
      run();
    }
  }

  /* ------------------------------------------------------------------ */
  /* Actions: interview record & review                                  */
  /* ------------------------------------------------------------------ */

  function addQA(projectId, roundId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    round.qa.push({ id: uid('qa'), question: '', answer: '', jpQuestion: '', jpAnswer: '' });
    project.updatedAt = now();
    saveState();
    renderRoute();
  }

  function deleteQA(projectId, roundId, qaId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    askConfirm('删除问答', '删除后该条问答会从本轮移除。确定继续吗？', () => {
      round.qa = round.qa.filter((qa) => qa.id !== qaId);
      project.updatedAt = now();
      saveState();
      toast('问答已删除', 'success');
      renderRoute();
    });
  }

  function collectQA(round) {
    $$('textarea[data-qa-q]').forEach((textarea) => {
      const qa = round.qa.find((item) => item.id === textarea.dataset.qaQ);
      if (qa) qa.question = textarea.value;
    });
    $$('textarea[data-qa-a]').forEach((textarea) => {
      const qa = round.qa.find((item) => item.id === textarea.dataset.qaA);
      if (qa) qa.answer = textarea.value;
    });
  }

  function saveQA(projectId, roundId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    collectQA(round);
    project.updatedAt = now();
    saveState();
    toast('面试问答已保存', 'success');
    renderRoute();
  }

  function generateReview(projectId, roundId, btn) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!project || !round) return;
    collectQA(round);
    if (!round.qa.length) {
      toast('请先添加至少一条问答', 'error');
      return;
    }
    const run = () => simulate(btn, '生成复盘中…', () => {
      const text = generateReviewText(round);
      round.review = text;
      round.reviewAt = now();
      logAI(project, '复盘', '生成本轮面试复盘。', text);
      project.updatedAt = now();
      saveState();
      toast('复盘已生成', 'success');
      renderRoute();
    });
    if (round.review) {
      askConfirm('重新生成复盘', '会覆盖当前复盘内容。确定继续吗？', run);
    } else {
      run();
    }
  }

  function saveReview(projectId, roundId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    round.review = val('round-review');
    project.updatedAt = now();
    saveState();
    toast('复盘已保存', 'success');
    renderRoute();
  }

  function translateRound(projectId, roundId, btn) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!project || !round) return;
    collectQA(round);
    if (!round.qa.length) {
      toast('请先添加至少一条问答', 'error');
      return;
    }
    const hasTranslations = round.qa.some((qa) => qa.jpQuestion || qa.jpAnswer);
    const run = () => simulate(btn, '翻译中…', () => {
      round.qa.forEach((qa) => {
        const translated = translateQA(qa);
        qa.jpQuestion = translated.jpQuestion;
        qa.jpAnswer = translated.jpAnswer;
      });
      logAI(project, '翻译', '将本轮问答翻译为日语。', '已生成日语版问答。');
      project.updatedAt = now();
      saveState();
      toast('日语翻译已生成', 'success');
      renderRoute();
    });
    if (hasTranslations) {
      askConfirm('重新翻译本轮问答', '会覆盖已有的日语问题和日语回答。确定继续吗？', run);
    } else {
      run();
    }
  }

  function saveTranslation(projectId, roundId) {
    const project = getProject(projectId);
    const round = project && getRound(project, roundId);
    if (!round) return;
    $$('textarea[data-jp-q]').forEach((textarea) => {
      const qa = round.qa.find((item) => item.id === textarea.dataset.jpQ);
      if (qa) qa.jpQuestion = textarea.value;
    });
    $$('textarea[data-jp-a]').forEach((textarea) => {
      const qa = round.qa.find((item) => item.id === textarea.dataset.jpA);
      if (qa) qa.jpAnswer = textarea.value;
    });
    project.updatedAt = now();
    saveState();
    toast('日语翻译已保存', 'success');
    renderRoute();
  }

 /* ------------------------------------------------------------------ */
  /* Actions: AI chat                                                    */
  /* ------------------------------------------------------------------ */

  function logAI(project, type, userText, aiText) {
    project.aiChat = project.aiChat || [];
    project.aiChat.push({ role: 'user', type, content: userText, at: now() });
    project.aiChat.push({ role: 'ai', type, content: aiText, at: now() });
    saveState();
  }

  function sendChat(projectId) {
    if (!guardAI()) return;
    const project = getProject(projectId);
    if (!project) return;
    const text = val('chat-input').trim();
    if (!text) {
      toast('请输入内容', 'error');
      return;
    }
    if (ui.chatBusy === projectId) return;
    project.aiChat.push({ role: 'user', type: '自由对话', content: text, at: now() });
    project.updatedAt = now();
    ui.chatBusy = projectId;
    saveState();
    renderRoute();
    setTimeout(() => {
      const current = getProject(projectId);
      if (!current) return;
      current.aiChat.push({ role: 'ai', type: '自由对话', content: mockReply(text), at: now() });
      current.updatedAt = now();
      ui.chatBusy = null;
      saveState();
      const parts = parseRoute();
      if (parts[0] === 'projects' && parts[1] === projectId && parts[2] === 'chat') renderRoute();
    }, 950);
  }

  function chatKeydown(event, projectId) {
    if (event.isComposing) return;
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      sendChat(projectId);
    }
  }

  /* ------------------------------------------------------------------ */
  /* Actions: mock interview                                             */
  /* ------------------------------------------------------------------ */

  function startMockInterview(btn) {
    simulate(btn, '准备中…', () => {
      const session = {
        id: uid('m'),
        status: 'active',
        startedAt: now(),
        endedAt: '',
        messages: [{ role: 'ai', text: MOCK_QUESTIONS[0] }],
        feedback: '',
        report: ''
      };
      state.interviews.unshift(session);
      saveState();
      navigate(`/interviews/${session.id}`);
    }, 650);
  }

  function sendMockAnswer(sessionId) {
    if (!guardAI()) return;
    const session = getSession(sessionId);
    if (!session || session.status !== 'active') return;
    if (ui.mockBusy === sessionId) return;
    const text = val('mock-answer').trim();
    if (!text) {
      toast('请输入回答', 'error');
      return;
    }
    session.messages.push({ role: 'user', text, jpAnswer: '' });
    ui.mockBusy = sessionId;
    saveState();
    renderRoute();

    setTimeout(() => {
      const current = getSession(sessionId);
      if (!current || current.status !== 'active') {
        ui.mockBusy = null;
        return;
      }
      const aiCount = current.messages.filter((m) => m.role === 'ai').length;
      const nextQuestion = MOCK_QUESTIONS[aiCount] || '最後に、何か伝えておきたいことはありますか？';
      current.messages.push({ role: 'ai', text: nextQuestion });
      ui.mockBusy = null;
      saveState();
      const parts = parseRoute();
      if (parts[0] === 'interviews' && parts[1] === sessionId) renderRoute();
    }, 950);
  }

  function mockKeydown(event, sessionId) {
    if (event.isComposing) return;
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      sendMockAnswer(sessionId);
    }
  }

  function endMockInterview(sessionId) {
    const session = getSession(sessionId);
    if (!session || session.status !== 'active') return;
    askConfirm('结束模拟面试', '结束后会生成本次点评与总结报告。确定继续吗？', () => {
      session.status = 'done';
      session.endedAt = now();
      session.feedback = generateMockFeedback(session);
      session.report = generateMockReport(session);
      ui.mockBusy = null;
      saveState();
      toast('模拟面试已结束，已生成点评与报告', 'success');
      renderRoute();
    });
  }

  function translateMock(sessionId, btn) {
    const session = getSession(sessionId);
    if (!session) return;
    const answered = session.messages.filter((m) => m.role === 'user');
    if (!answered.length) {
      toast('本次没有可翻译的回答', 'error');
      return;
    }
    const hasTranslations = answered.some((m) => m.jpAnswer);
    const run = () => simulate(btn, '翻译中…', () => {
      answered.forEach((message) => {
        message.jpAnswer = mockTranslateAnswer(message.text);
      });
      saveState();
      toast('日语翻译已生成', 'success');
      renderRoute();
    });
    if (hasTranslations) {
      askConfirm('重新翻译问答', '会覆盖已有的日语翻译。确定继续吗？', run);
    } else {
      run();
    }
  }

  function saveMockResult(sessionId) {
    const session = getSession(sessionId);
    if (!session) return;
    $$('textarea[data-jp-answer]').forEach((textarea) => {
      const rawIndex = textarea.dataset.jpAnswer;
      if (rawIndex === '' || rawIndex == null) return;
      const index = Number(rawIndex);
      if (Number.isFinite(index) && session.messages[index]) {
        session.messages[index].jpAnswer = textarea.value;
      }
    });
    const feedback = $('#mock-feedback');
    const report = $('#mock-report');
    if (feedback) session.feedback = feedback.value;
    if (report) session.report = report.value;
    saveState();
    toast('结果已保存', 'success');
    renderRoute();
  }

  /* ------------------------------------------------------------------ */
  /* Actions: question bank                                              */
  /* ------------------------------------------------------------------ */

  function updateFileName(input) {
    const label = $('#csv-file-name');
    if (!label) return;
    const file = input.files && input.files[0];
    label.textContent = file ? file.name : '未选择文件';
  }

  function parseCSV(text) {
    const source = String(text || '').replace(/^﻿/, '');
    const rows = [];
    let row = [];
    let field = '';
    let inQuotes = false;

    for (let i = 0; i < source.length; i += 1) {
      const char = source[i];
      if (inQuotes) {
        if (char === '"') {
          if (source[i + 1] === '"') {
            field += '"';
            i += 1;
          } else {
            inQuotes = false;
          }
        } else {
          field += char;
        }
      } else if (char === '"') {
        inQuotes = true;
      } else if (char === ',') {
        row.push(field);
        field = '';
      } else if (char === '\n') {
        row.push(field);
        rows.push(row);
        row = [];
        field = '';
      } else if (char !== '\r') {
        field += char;
      }
    }
    if (field.length || row.length) {
      row.push(field);
      rows.push(row);
    }
    return rows.filter((item) => item.some((cell) => String(cell).trim() !== ''));
  }

  function processCSVRows(rows) {
    if (!rows.length) throw new Error(t('CSV 为空'));
    const headers = rows[0].map((h) => String(h).trim().toLowerCase());
    const required = ['exam', 'question_text', 'option_a', 'option_b', 'option_c', 'option_d', 'answer'];
    const missingHeaders = required.filter((field) => !headers.includes(field));
    if (missingHeaders.length) {
      throw new Error(t('缺少必填列：{cols}', { cols: missingHeaders.join(', ') }));
    }

    const result = { total: rows.length - 1, success: 0, failed: 0, skipped: 0, errors: [] };
    const seen = new Set();

    for (let index = 1; index < rows.length; index += 1) {
      const row = rows[index];
      const record = {};
      headers.forEach((header, column) => {
        record[header] = String(row[column] == null ? '' : row[column]).trim();
      });

      const examKey = normalizeExam(record.exam);
      const reasonList = [];
      if (!examKey) reasonList.push(t('exam 不在支持范围内'));
      ['question_text', 'option_a', 'option_b', 'option_c', 'option_d', 'answer'].forEach((field) => {
        if (!record[field]) reasonList.push(t('{field} 为空', { field }));
      });
      if (record.answer && !/^[A-D]$/.test(record.answer.toUpperCase())) {
        reasonList.push(t('answer 必须是 A/B/C/D'));
      }
      if ((record.passage_text || record.passage_image_urls) && !record.passage_key) {
        reasonList.push(t('passage_text / passage_image_urls 必须配合 passage_key 使用'));
      }
      if (reasonList.length) {
        result.failed += 1;
        result.errors.push({ row: index + 1, reason: reasonList.join('；') });
        continue;
      }

      const externalId = record.external_id || '';
      if (externalId) {
        const duplicateKey = `${examKey}::${externalId}`;
        const exists = state.questions.some((q) => q.exam === examKey && q.externalId === externalId);
        if (exists || seen.has(duplicateKey)) {
          result.skipped += 1;
          continue;
        }
        seen.add(duplicateKey);
      }

      state.questions.push({
        id: uid('q'),
        exam: examKey,
        section: record.section || '',
        year: record.year || '',
        questionNo: record.question_no || '',
        category: record.category || '',
        passage: record.passage_text ? { text: record.passage_text } : undefined,
        text: record.question_text,
        options: [record.option_a, record.option_b, record.option_c, record.option_d],
        answer: record.answer.toUpperCase(),
        explanation: record.explanation || '',
        sourceUrl: record.source_url || '',
        externalId,
        wrong: false,
        aiExplanation: ''
      });
      result.success += 1;
    }

    saveState();
    return result;
  }

  function importCSV(btn) {
    const input = $('#csv-file');
    const file = input && input.files && input.files[0];
    if (!file) {
      toast('请先选择 CSV 文件', 'error');
      return;
    }
    const original = btn ? btn.innerHTML : '';
    if (btn) {
      btn.disabled = true;
      btn.innerHTML = `<span class="spinner"></span>${esc(translateText('导入中…'))}`;
    }
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const rows = parseCSV(reader.result);
        const result = processCSVRows(rows);
        ui.importResult = result;
        const container = $('#import-result');
        if (container) {
          container.innerHTML = importResultHTML(result);
          translateUI(container);
        }
        toast(t('导入完成：{s} 条成功，{f} 条失败', { s: result.success, f: result.failed }), result.failed ? 'info' : 'success');
      } catch (error) {
        console.error(error);
        toast(error.message || '导入失败', 'error');
      } finally {
        if (btn) {
          btn.disabled = false;
          btn.innerHTML = original;
        }
      }
    };
    reader.onerror = () => {
      toast('读取文件失败', 'error');
      if (btn) {
        btn.disabled = false;
        btn.innerHTML = original;
      }
    };
    reader.readAsText(file, 'UTF-8');
  }

  function csvCell(value) {
    const text = String(value == null ? '' : value);
    return /[",\n]/.test(text) ? `"${text.replace(/"/g, '""')}"` : text;
  }

  function downloadTemplate() {
    const headers = [
      'exam', 'section', 'year', 'question_no', 'category', 'question_text',
      'option_a', 'option_b', 'option_c', 'option_d', 'answer', 'explanation',
      'image_urls', 'source_url', 'external_id', 'passage_key', 'passage_text',
      'passage_image_urls'
    ];
    const sample = [
      '応用情報技術者', '午前', '2025春', '1', 'システム構成',
      'MTBFが900時間、MTTRが100時間のシステムの稼働率はどれか。',
      '80%', '90%', '95%', '99%', 'B',
      '稼働率 = MTBF ÷（MTBF + MTTR）= 90%', '', '', 'sample-ap-1', '', '', ''
    ];
    const csv = `﻿${[headers, sample].map((row) => row.map(csvCell).join(',')).join('\r\n')}`;
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = url;
    anchor.download = 'jobflow-question-template.csv';
    anchor.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    toast('CSV 模板已下载', 'success');
  }

  function toggleCategoryField() {
    const mode = document.querySelector('input[name="practice-mode"]:checked')?.value;
    const field = $('#category-field');
    if (field) field.classList.toggle('hidden', mode !== 'category');
  }

  function startPractice(examKey) {
    const exam = EXAMS[examKey];
    if (!exam) return;
    const mode = document.querySelector('input[name="practice-mode"]:checked')?.value || 'random';
    const category = mode === 'category' ? val('practice-category') : '';
    if (mode === 'category' && !category) {
      toast('请选择知识点', 'error');
      return;
    }
    const questions = state.questions.filter(
      (q) => q.exam === examKey && (mode === 'random' || q.category === category)
    );
    if (!questions.length) {
      toast('这个范围没有题目', 'error');
      return;
    }
    ui.practice = {
      exam: examKey,
      ids: groupByPassage(shuffle(questions)).map((q) => q.id),
      index: 0,
      submitted: false,
      selected: null,
      correct: 0,
      answered: 0,
      mode,
      category,
      from: 'bank',
      finished: false
    };
    navigate('/bank/practice');
  }

  function submitPractice() {
    const practice = ui.practice;
    if (!practice || practice.submitted) return;
    const question = state.questions.find((q) => q.id === practice.ids[practice.index]);
    if (!question) return;
    const checked = document.querySelector('input[name="practice-option"]:checked');
    if (!checked) {
      toast('请选择一个选项', 'error');
      return;
    }
    practice.selected = checked.value;
    practice.submitted = true;
    practice.answered += 1;
    if (practice.selected === question.answer) {
      practice.correct += 1;
    } else {
      question.wrong = true;
    }
    saveState();
    renderRoute();
  }

  function nextPractice() {
    const practice = ui.practice;
    if (!practice) return;
    if (practice.index + 1 >= practice.ids.length) {
      practice.finished = true;
    } else {
      practice.index += 1;
      practice.submitted = false;
      practice.selected = null;
    }
    renderRoute();
  }

  function aiExplainPractice(questionId, btn) {
    const question = state.questions.find((q) => q.id === questionId);
    if (!question) return;
    simulate(btn, '生成解析中…', () => {
      question.aiExplanation = generateExplanation(question);
      saveState();
      toast('AI 解析已生成并保存', 'success');
      renderRoute();
    });
  }

  function endPractice() {
    const practice = ui.practice;
    const destination = practice && practice.from === 'wrong' ? `/bank/wrong/${practice.exam}` : '/bank';
    if (!practice) {
      navigate('/bank');
      return;
    }
    askConfirm('结束练习', '练习记录会保存到历史，确定结束吗？', () => {
      ui.practice = null;
      navigate(destination);
    });
  }

  function startWrongPractice(examKey) {
    const questions = state.questions.filter((q) => q.exam === examKey && q.wrong);
    if (!questions.length) {
      toast('这个资格还没有错题', 'error');
      return;
    }
    ui.practice = {
      exam: examKey,
      ids: groupByPassage(shuffle(questions)).map((q) => q.id),
      index: 0,
      submitted: false,
      selected: null,
      correct: 0,
      answered: 0,
      mode: 'wrong',
      category: '',
      from: 'wrong',
      finished: false
    };
    navigate('/bank/practice');
  }

  function startSinglePractice(questionId) {
    const question = state.questions.find((q) => q.id === questionId);
    if (!question) return;
    ui.practice = {
      exam: question.exam,
      ids: [question.id],
      index: 0,
      submitted: false,
      selected: null,
      correct: 0,
      answered: 0,
      mode: 'wrong',
      category: '',
      from: 'wrong',
      finished: false
    };
    navigate('/bank/practice');
  }

  function removeWrong(questionId) {
    const question = state.questions.find((q) => q.id === questionId);
    if (!question) return;
    question.wrong = false;
    saveState();
    toast('已从错题本移除', 'success');
    renderRoute();
  }

  /* ------------------------------------------------------------------ */
  /* Actions: qualifications & settings                                  */
  /* ------------------------------------------------------------------ */

  function openQualificationModal(qualificationId) {
    const qualification = qualificationId
      ? state.qualifications.find((item) => item.id === qualificationId)
      : null;
    openModal({
      title: qualification ? '编辑资格' : '新增资格',
      subtitle: '分数可以填数字，也可以填「合格」等结果。',
      body: `<div class="field">
          <label class="label" for="qual-name">资格名 <span class="req">*</span></label>
          <input id="qual-name" class="input" value="${esc(qualification ? qualification.name : '')}" placeholder="例：基本情報技術者">
        </div>
        <div class="form-grid">
          <div class="field">
            <label class="label" for="qual-date">取得日 <span class="req">*</span></label>
            <input id="qual-date" type="date" class="input" value="${esc(qualification ? qualification.date : todayISO())}">
          </div>
          <div class="field">
            <label class="label" for="qual-score">分数 / 结果</label>
            <input id="qual-score" class="input" value="${esc(qualification ? qualification.score : '')}" placeholder="例：780 / 合格">
          </div>
        </div>`,
      footer: `<button type="button" class="btn btn-secondary" onclick="App.closeModal()">取消</button>
        <button type="button" class="btn btn-primary" onclick="App.saveQualification('${qualificationId || ''}')">保存</button>`
    });
  }

  function saveQualification(qualificationId) {
    const name = val('qual-name').trim();
    const date = val('qual-date');
    const score = val('qual-score').trim();
    if (!name) {
      toast('请填写资格名', 'error');
      return;
    }
    if (!date) {
      toast('请选择取得日', 'error');
      return;
    }
    if (qualificationId) {
      const qualification = state.qualifications.find((item) => item.id === qualificationId);
      if (!qualification) return;
      qualification.name = name;
      qualification.date = date;
      qualification.score = score;
    } else {
      state.qualifications.push({ id: uid('qual'), name, date, score });
    }
    saveState();
    closeModal();
    toast(qualificationId ? '资格记录已更新' : '资格记录已添加', 'success');
    renderRoute();
  }

  function deleteQualification(qualificationId) {
    askConfirm('删除资格记录', '确定删除这条资格记录吗？', () => {
      state.qualifications = state.qualifications.filter((item) => item.id !== qualificationId);
      saveState();
      toast('资格记录已删除', 'success');
      renderRoute();
    });
  }

  function saveSettings() {
    state.settings = {
      aiConfigured: !!($('#ai-enabled') && $('#ai-enabled').checked),
      endpoint: val('ai-endpoint').trim(),
      apiKey: val('ai-key').trim(),
      model: val('ai-model').trim(),
      uiLanguage: state.settings.uiLanguage
    };
    saveState();
    updateAIStatus();
    toast('设置已保存', 'success');
    renderRoute();
  }

  function testAIConnection(btn) {
    if (!state.settings.aiConfigured) {
      toast('请先启用 AI 服务', 'error');
      return;
    }
    simulate(btn, '测试中…', () => {
      toast('连接成功（原型模拟）', 'success');
    }, 800);
  }

  function resetDemo() {
    askConfirm('重置演示数据', '将清除本地修改，并恢复初始演示数据。确定继续吗？', () => {
      try {
        localStorage.removeItem(STORAGE_KEY);
      } catch (error) {
        console.warn(error);
      }
      location.reload();
    });
  }

  /* ------------------------------------------------------------------ */
  /* Init                                                                */
  /* ------------------------------------------------------------------ */

  function recoverGeneratingDrafts() {
    let changed = false;
    state.projects.forEach((project) => {
      if (project.selfIntro && project.selfIntro.pending && project.selfIntro.pending.generating) {
        project.selfIntro.pending = {
          text: generateIntroDraft(project),
          generating: false,
          createdAt: now()
        };
        changed = true;
      }
    });
    if (changed) saveState();
  }

  window.App = {
    navigate,
    toggleSidebar,
    setLanguage,
    toggleLanguage,
    filterProjects() {
      ui.projectSearch = ($('#project-search') && $('#project-search').value) || '';
      ui.projectType = ($('#project-type') && $('#project-type').value) || 'all';
      const list = $('#project-list');
      if (list) {
        list.innerHTML = renderProjectList(filteredProjects());
        translateUI(list);
      }
    },
    clearFilters() {
      ui.projectSearch = '';
      ui.projectType = 'all';
      renderRoute();
    },
    saveProject,
    syncProjectType,
    openRoundModal,
    saveRound,
    deleteRound,
    saveIntroFinal,
    savePending,
    adoptPending,
    discardPending,
    generateIntroRewrite,
    handleAttachment,
    removeAttachment,
    addReverse,
    deleteReverse,
    saveReverse,
    generateReverseCandidates,
    addSelectedCandidates,
    clearCandidates,
    rewriteReverse,
    addQA,
    deleteQA,
    saveQA,
    generateReview,
    saveReview,
    translateRound,
    saveTranslation,
    sendChat,
    chatKeydown,
    startMockInterview,
    sendMockAnswer,
    mockKeydown,
    endMockInterview,
    translateMock,
    saveMockResult,
    updateFileName,
    importCSV,
    downloadTemplate,
    toggleCategoryField,
    startPractice,
    submitPractice,
    nextPractice,
    aiExplainPractice,
    endPractice,
    startWrongPractice,
    startSinglePractice,
    removeWrong,
    openQualificationModal,
    saveQualification,
    deleteQualification,
    saveSettings,
    testAIConnection,
    resetDemo,
    closeModal,
    runConfirm
  };

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') {
      closeModal();
      closeSidebar();
    }
  });

  window.addEventListener('hashchange', renderRoute);

  document.addEventListener('click', (event) => {
    if (event.target.closest('.nav-link')) closeSidebar();
  });

  renderShell();
  recoverGeneratingDrafts();
  renderRoute();
})();
