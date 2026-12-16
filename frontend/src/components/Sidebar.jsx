import {
  BarChart3,
  Code2,
  Cpu,
  History,
  MessageSquare,
  Moon,
  Plus,
  Settings,
  Sparkles,
  Sun,
  Trash2,
  X
} from 'lucide-react'

const NAV_ITEMS = [
  { id: 'chat', label: 'AI Chat', icon: MessageSquare },
  { id: 'coding', label: 'Coding Assistant', icon: Code2 },
  { id: 'analytics', label: 'Data Analyst', icon: BarChart3 },
  { id: 'models', label: 'Model Comparison', icon: Cpu },
  { id: 'history', label: 'Chat History', icon: History },
  { id: 'settings', label: 'Settings', icon: Settings }
]

export default function Sidebar({
  mode,
  setMode,
  onNewChat,
  historyList,
  activeSessionId,
  onSelectConversation,
  onDeleteConversation,
  mobileOpen,
  onCloseMobile,
  health,
  t,
  theme,
  onToggleTheme
}) {
  return (
    <>
      {mobileOpen && <div className="sidebar-backdrop" onClick={onCloseMobile} />}
      <aside className={`sidebar ${mobileOpen ? 'open' : ''}`}>
        <div className="brand-row">
          <div className="brand">
            <div className="brand-mark">
              <Sparkles size={19} />
            </div>
            <div>
              <b>{t.brandTitle}</b>
              <span>{t.brandSub}</span>
            </div>
          </div>
          <button className="icon-btn mobile-only" onClick={onCloseMobile} aria-label="Close menu">
            <X size={18} />
          </button>
        </div>

        <button
          className="new-chat"
          onClick={() => {
            onNewChat()
            onCloseMobile()
          }}
        >
          <Plus size={17} /> {t.newChat}
        </button>

        <div className="nav-label">{t.workspace}</div>
        <nav className="nav-list">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon
            return (
              <button
                key={item.id}
                className={`nav-item ${mode === item.id ? 'active' : ''}`}
                onClick={() => {
                  setMode(item.id)
                  onCloseMobile()
                }}
              >
                <Icon size={17} />
                <span>{t.nav[item.id] || item.label}</span>
              </button>
            )
          })}
        </nav>

        <div className="nav-label">{t.recentChats}</div>
        <div className="recent-list">
          {historyList.length === 0 ? (
            <div className="recent-empty">{t.noSavedChats}</div>
          ) : (
            historyList.slice(0, 8).map((item) => (
              <div
                key={item.sessionId}
                className={`recent-item ${item.sessionId === activeSessionId ? 'active' : ''}`}
              >
                <button
                  className="recent-title"
                  onClick={() => {
                    onSelectConversation(item.sessionId)
                    onCloseMobile()
                  }}
                  title={item.title}
                >
                  {item.title}
                </button>
                <button
                  className="recent-delete"
                  onClick={(e) => {
                    e.stopPropagation()
                    onDeleteConversation(item.sessionId)
                  }}
                  title={t.deleteConversation}
                  aria-label={t.deleteConversation}
                >
                  <Trash2 size={13} />
                </button>
              </div>
            ))
          )}
        </div>

        <div className="sidebar-bottom">
          <button
            type="button"
            className="nav-item theme-btn"
            onClick={onToggleTheme}
            style={{ width: '100%', marginBottom: 8 }}
          >
            {theme === 'light' ? <Moon size={16} /> : <Sun size={16} />}
            <span>{theme === 'light' ? t.themeDark : t.themeLight}</span>
          </button>
          <div className="profile" onClick={() => { setMode('settings'); onCloseMobile() }} role="button" tabIndex={0}>
            <div className="avatar">NG</div>
            <div>
              <b>{t.personalWorkspace}</b>
              <span>
                {health?.databaseConnected ? t.mysqlConnected : t.checkDbConfig}
              </span>
            </div>
            <Settings size={16} />
          </div>
        </div>
      </aside>
    </>
  )
}
