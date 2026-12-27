/**
 * 导航图标：统一 24×24 线性风格，1.7 描边
 * 单独维护避免散落在模板里，侧边栏与空态提示共用
 */
const svg = (paths) =>
  '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" ' +
  'stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' +
  paths +
  '</svg>'

export const ICONS = {
  refresh: svg('<path d="M21 10a9 9 0 0 0-16-4L3 9m0-6v6h6M3 14a9 9 0 0 0 16 4l2-3m0 6v-6h-6"/>'),
  plus: svg('<path d="M5 12h14M12 5v14"/>'),
  download: svg('<path d="M12 3v12m-5-5 5 5 5-5M4 15v4a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-4"/>'),
  upload: svg('<path d="M12 16V3M7 8l5-5 5 5M4 15v4a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-4"/>'),
  eye: svg('<path d="M1 12Q12-4 23 12Q12 28 1 12Z"/><circle cx="12" cy="12" r="3.5"/>'),
  hidden: svg('<path d="M2 2l20 20M4.5 8Q3 9 1 12q6 9 14 7M9 5q8-2 14 7l-3 4M9 9a4 4 0 0 0 6 6"/>'),
  menu: svg('<path d="M3 5h18M3 12h18M3 19h18"/>'),
  filters: svg('<path d="M3 7h7m4 0h7M3 17h11m4 0h3"/><circle cx="12" cy="7" r="2"/><circle cx="16" cy="17" r="2"/>'),
  check: svg('<path d="m3 12 6 6L21 5"/>'),
  next: svg('<path d="m9 5 7 7-7 7"/>'),
  send: svg('<path d="m3 3 19 9L3 21l3-9z" fill="currentColor"/><path d="M5 12h9" stroke="white"/>'),
  copy: svg('<rect x="8" y="8" width="12" height="13" rx="2"/><path d="M15 5V3H3v12h2"/>'),
  // 工作台：四宫格
  home: svg(
    '<rect x="3.5" y="3.5" width="7" height="7" rx="1.6"/>' +
      '<rect x="13.5" y="3.5" width="7" height="7" rx="1.6"/>' +
      '<rect x="3.5" y="13.5" width="7" height="7" rx="1.6"/>' +
      '<rect x="13.5" y="13.5" width="7" height="7" rx="1.6"/>'
  ),
  // 合同起草：带笔的文档
  draft: svg(
    '<path d="M13.5 3.5H7a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2v-7"/>' +
      '<path d="M18.4 3.6a1.9 1.9 0 0 1 2.7 2.7L13 14.4l-3.4.8.8-3.4 7.9-8.2z"/>'
  ),
  contracts: svg('<path d="M9 6h12M9 12h12M9 18h12M4 6h.5M4 12h.5M4 18h.5"/>'),
  performance: svg('<rect x="4" y="3" width="16" height="18" rx="2"/><path d="M8 8h5M8 12h8M8 16h8"/>'),
  templates: svg('<path d="M3 4q5-1 9 2 4-3 9-2v15q-5-1-9 2-4-3-9-2ZM12 6v15"/>'),
  chat: svg('<circle cx="10" cy="10" r="7.5"/><path d="m16 16 5 5"/>'),
  // 法律依据库：天平（简化为立柱 + 两侧托盘，缩小后仍可辨认）
  legal: svg(
    '<path d="M12 4.5v15"/>' +
      '<path d="M7.5 19.5h9"/>' +
      '<path d="M5 7.5h14"/>' +
      '<path d="M5 7.5 2.8 13a2.3 2.3 0 0 0 4.4 0L5 7.5z"/>' +
      '<path d="M19 7.5 16.8 13a2.3 2.3 0 0 0 4.4 0L19 7.5z"/>'
  ),
  model: svg('<path d="m12 2 9 5v10l-9 5-9-5V7ZM3 7l9 5 9-5M12 12v10"/>'),
  // 统计报表：柱状图
  reports: svg(
    '<path d="M4 20h16"/>' +
      '<rect x="5.5" y="11" width="3.4" height="6.5" rx="1"/>' +
      '<rect x="10.3" y="6.5" width="3.4" height="11" rx="1"/>' +
      '<rect x="15.1" y="13.5" width="3.4" height="4" rx="1"/>'
  ),
  // 站内消息：铃铛
  messages: svg(
    '<path d="M6.5 16.5V11a5.5 5.5 0 0 1 11 0v5.5l1.6 2.2H4.9l1.6-2.2z"/>' +
      '<path d="M10 20.5a2.1 2.1 0 0 0 4 0"/>'
  ),
  // 系统管理：齿轮
  admin: svg(
    '<circle cx="12" cy="12" r="3"/>' +
      '<path d="M19.6 14.2a1.6 1.6 0 0 0 .3 1.8l.1.1a1.9 1.9 0 1 1-2.7 2.7l-.1-.1a1.6 1.6 0 0 0-1.8-.3 1.6 1.6 0 0 0-1 1.5v.2a1.9 1.9 0 0 1-3.8 0v-.1a1.6 1.6 0 0 0-1-1.5 1.6 1.6 0 0 0-1.8.3l-.1.1a1.9 1.9 0 1 1-2.7-2.7l.1-.1a1.6 1.6 0 0 0 .3-1.8 1.6 1.6 0 0 0-1.5-1H3.8a1.9 1.9 0 0 1 0-3.8h.1a1.6 1.6 0 0 0 1.5-1 1.6 1.6 0 0 0-.3-1.8l-.1-.1a1.9 1.9 0 1 1 2.7-2.7l.1.1a1.6 1.6 0 0 0 1.8.3h.1a1.6 1.6 0 0 0 1-1.5V3.8a1.9 1.9 0 0 1 3.8 0v.1a1.6 1.6 0 0 0 1 1.5 1.6 1.6 0 0 0 1.8-.3l.1-.1a1.9 1.9 0 1 1 2.7 2.7l-.1.1a1.6 1.6 0 0 0-.3 1.8v.1a1.6 1.6 0 0 0 1.5 1h.2a1.9 1.9 0 0 1 0 3.8h-.1a1.6 1.6 0 0 0-1.5 1z"/>'
  ),
  // 搜索
  search: svg('<circle cx="11" cy="11" r="6.5"/><path d="M20 20l-3.6-3.6"/>'),
  // 退出
  logout: svg(
    '<path d="M9.5 20.5H6a2 2 0 0 1-2-2v-13a2 2 0 0 1 2-2h3.5"/>' +
      '<path d="M15.5 16.5 20 12l-4.5-4.5"/><path d="M20 12H9.5"/>'
  )
}
