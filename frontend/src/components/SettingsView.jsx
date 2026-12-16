import { useEffect, useState } from 'react'
import { CheckCircle2, Database, RefreshCw, Save, ShieldCheck, AlertTriangle } from 'lucide-react'

export default function SettingsView({
  preferences,
  modelsData,
  health,
  voiceLang,
  setVoiceLang,
  onSavePreferences,
  onRefreshHealth,
  t
}) {
  const [form, setForm] = useState(
    preferences || {
      defaultProvider: 'gemini',
      defaultModel: 'gemini-3.5-flash-lite',
      responseLanguage: 'English',
      systemStyle: 'balanced',
      voiceEnabled: true
    }
  )
  const [saving, setSaving] = useState(false)
  const [notice, setNotice] = useState('')

  useEffect(() => {
    if (preferences) setForm(preferences)
  }, [preferences])

  const models = modelsData?.models || []

  const submit = async (e) => {
    e.preventDefault()
    setSaving(true)
    setNotice('')
    try {
      await onSavePreferences(form)
      setNotice(t.settings.savedMsg)
    } catch (err) {
      setNotice(err.message || 'Could not save preferences.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <section className="content">
      <div className="page-head">
        <div>
          <div className="eyebrow">{t.settings.eyebrow}</div>
          <h1>{t.settings.title}</h1>
          <p className="subtitle">{t.settings.subtitle}</p>
        </div>
        <button className="secondary-btn" onClick={onRefreshHealth}>
          <RefreshCw size={15} /> {t.settings.recheckHealth}
        </button>
      </div>

      <div className="settings-grid">
        <form className="card-section" onSubmit={submit}>
          <h2>{t.settings.preferencesTitle}</h2>
          <div className="form-group">
            <label>{t.settings.defaultModel}</label>
            <select
              value={`${form.defaultProvider}::${form.defaultModel}`}
              onChange={(e) => {
                const [prov, mod] = e.target.value.split('::')
                setForm((f) => ({ ...f, defaultProvider: prov, defaultModel: mod }))
              }}
            >
              {models.length > 0 ? (
                models.map((m) => (
                  <option key={`${m.provider}::${m.modelId}`} value={`${m.provider}::${m.modelId}`}>
                    {m.providerLabel} — {m.displayName}
                  </option>
                ))
              ) : (
                <option value="gemini::gemini-3.5-flash-lite">Google Gemini — Gemini 3.5 Flash-Lite</option>
              )}
            </select>
          </div>

          <div className="form-group">
            <label>{t.settings.responseLanguage}</label>
            <select
              value={form.responseLanguage}
              onChange={(e) => setForm((f) => ({ ...f, responseLanguage: e.target.value }))}
            >
              <option value="English">Simple English</option>
              <option value="Tamil">Tamil (தமிழ்)</option>
              <option value="Bilingual">Tamil + English (Bilingual)</option>
            </select>
          </div>

          <div className="form-group">
            <label>{t.settings.explanationStyle}</label>
            <select
              value={form.systemStyle}
              onChange={(e) => setForm((f) => ({ ...f, systemStyle: e.target.value }))}
            >
              <option value="auto">Auto (Default - Adaptive)</option>
              <option value="brief">Brief (1-5 sentences)</option>
              <option value="balanced">Balanced (Examples & structure)</option>
              <option value="detailed">Detailed (Comprehensive)</option>
            </select>
          </div>

          <div className="form-group">
            <label>{t.settings.voiceLangLabel}</label>
            <select value={voiceLang} onChange={(e) => setVoiceLang(e.target.value)}>
              <option value="en-IN">English (India - en-IN)</option>
              <option value="en-US">English (US - en-US)</option>
              <option value="ta-IN">Tamil (India - ta-IN)</option>
            </select>
          </div>

          <label className="checkbox-row">
            <input
              type="checkbox"
              checked={Boolean(form.voiceEnabled)}
              onChange={(e) => setForm((f) => ({ ...f, voiceEnabled: e.target.checked }))}
            />
            <span>{t.settings.voiceToggle}</span>
          </label>

          {notice && <div className="test-banner ok">{notice}</div>}

          <button type="submit" className="primary" disabled={saving}>
            <Save size={15} /> {saving ? t.settings.saving : t.settings.saveBtn}
          </button>
        </form>

        <div className="card-section">
          <h2>{t.settings.systemTitle}</h2>
          <div className="health-list">
            <div className="health-item">
              <Database size={18} />
              <div>
                <b>{t.settings.mysqlDb}</b>
                <span>
                  {health?.databaseConnected
                    ? `${t.settings.connected} (MySQL ${health.databaseVersion})`
                    : t.settings.notConnected}
                </span>
              </div>
              {health?.databaseConnected ? (
                <CheckCircle2 size={18} className="icon-ok" />
              ) : (
                <AlertTriangle size={18} className="icon-warn" />
              )}
            </div>

            <div className="health-item">
              <ShieldCheck size={18} />
              <div>
                <b>{t.settings.configuredProviders}</b>
                <span>{health?.configuredProviders ?? 0} {t.settings.providersSuffix}</span>
              </div>
            </div>
          </div>

          <div className="env-guide">
            <h3>{t.settings.envTitle}</h3>
            <p>
              For security, API keys and database passwords are <strong>never</strong> stored in the React frontend.
              Configure them in <code>New-Generation-AI/.env</code> (copied from <code>.env.example</code>) or as Windows environment variables:
            </p>
            <ul>
              <li><code>DB_USERNAME</code> and <code>DB_PASSWORD</code> — your MySQL login</li>
              <li><code>GEMINI_API_KEY</code> — from Google AI Studio</li>
              <li><code>OPENAI_API_KEY</code> / <code>ANTHROPIC_API_KEY</code> — optional extra providers</li>
            </ul>
          </div>
        </div>
      </div>
    </section>
  )
}
