import { useMemo, useState } from 'react'
import { MessageSquare, RefreshCw, Search, Trash2 } from 'lucide-react'

export default function HistoryView({
  historyList,
  onOpenConversation,
  onDeleteConversation,
  onRefresh,
  t
}) {
  const [query, setQuery] = useState('')

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase()
    if (!q) return historyList
    return historyList.filter(
      (c) =>
        c.title?.toLowerCase().includes(q) ||
        c.model?.toLowerCase().includes(q) ||
        c.provider?.toLowerCase().includes(q)
    )
  }, [historyList, query])

  return (
    <section className="content">
      <div className="page-head">
        <div>
          <div className="eyebrow">{t.history.eyebrow}</div>
          <h1>{t.history.title}</h1>
          <p className="subtitle">{t.history.subtitle}</p>
        </div>
        <button className="secondary-btn" onClick={onRefresh}>
          <RefreshCw size={15} /> {t.history.refresh}
        </button>
      </div>

      <div className="search-bar">
        <Search size={16} />
        <input
          type="text"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder={t.history.searchPlaceholder}
        />
      </div>

      {filtered.length === 0 ? (
        <div className="empty-card">
          <MessageSquare size={26} />
          <h3>{t.history.emptyTitle}</h3>
          <p>{t.history.emptySub}</p>
        </div>
      ) : (
        <div className="history-grid">
          {filtered.map((item) => (
            <div key={item.sessionId} className="history-card">
              <div className="history-meta">
                <span className="msg-model-badge">{item.provider} / {item.model}</span>
                <small>{item.messageCount} {t.history.messagesCount}</small>
              </div>
              <h3>{item.title}</h3>
              <p className="history-time">
                {t.history.updated}: {item.updatedAt ? new Date(item.updatedAt).toLocaleString() : '—'}
              </p>
              <div className="history-actions">
                <button className="primary" onClick={() => onOpenConversation(item.sessionId)}>
                  {t.history.openChat}
                </button>
                <button
                  className="secondary-btn danger"
                  onClick={() => {
                    if (window.confirm(t.confirmDelete)) {
                      onDeleteConversation(item.sessionId)
                    }
                  }}
                >
                  <Trash2 size={14} /> {t.history.deleteBtn}
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </section>
  )
}
