import { useState } from 'react'
import { Activity, CheckCircle2, Cpu, RefreshCw, Send, ShieldAlert, Star } from 'lucide-react'
import { api } from '../services/api.js'
import MarkdownRenderer from './MarkdownRenderer.jsx'

export default function ModelsView({
  modelsData,
  preferences,
  selectedProvider,
  selectedModel,
  onSelectModel,
  onRefreshModels,
  onSaveDefaultModel,
  t,
  language
}) {
  const [testingKey, setTestingKey] = useState('')
  const [testResult, setTestResult] = useState(null)
  const [sandboxPrompt, setSandboxPrompt] = useState('Explain what New Generation AI does in 2 simple sentences.')
  const [sandboxReply, setSandboxReply] = useState(null)
  const [sandboxBusy, setSandboxBusy] = useState(false)
  const [sandboxError, setSandboxError] = useState('')
  const [compareResults, setCompareResults] = useState(null)
  const [compareBusy, setCompareBusy] = useState(false)

  const providers = modelsData?.providers || []
  const models = modelsData?.models || []

  const runConnectionTest = async (provider, model) => {
    const key = `${provider}::${model}`
    setTestingKey(key)
    setTestResult(null)
    try {
      const res = await api.testModel(provider, model)
      setTestResult(res)
    } catch (e) {
      setTestResult({
        status: 'error',
        provider,
        model,
        connected: false,
        message: e.message || 'Connection test failed.'
      })
    } finally {
      setTestingKey('')
    }
  }

  const runSandboxPrompt = async () => {
    if (!sandboxPrompt.trim() || sandboxBusy) return
    setSandboxBusy(true)
    setSandboxError('')
    setSandboxReply(null)
    try {
      const sessionId = `model-test-${Date.now()}`
      const res = await api.sendChat({
        sessionId,
        prompt: sandboxPrompt.trim(),
        provider: selectedProvider,
        model: selectedModel,
        language: language || preferences?.responseLanguage || 'English'
      })
      setSandboxReply(res)
    } catch (e) {
      setSandboxError(e.message || 'Model request failed.')
    } finally {
      setSandboxBusy(false)
    }
  }

  const runCompare = async () => {
    if (!sandboxPrompt.trim() || compareBusy) return
    setCompareBusy(true)
    setSandboxError('')
    setCompareResults(null)
    try {
      const res = await api.compareModels({
        prompt: sandboxPrompt.trim(),
        language: language || preferences?.responseLanguage || 'English'
      })
      setCompareResults(res.results || [])
    } catch (e) {
      setSandboxError(e.message || 'Model comparison failed.')
    } finally {
      setCompareBusy(false)
    }
  }

  return (
    <section className="content">
      <div className="page-head">
        <div>
          <div className="eyebrow">{t.models.eyebrow}</div>
          <h1>{t.models.title}</h1>
          <p className="subtitle">{t.models.subtitle}</p>
        </div>
        <button className="secondary-btn" onClick={onRefreshModels}>
          <RefreshCw size={15} /> {t.models.refresh}
        </button>
      </div>

      <div className="provider-grid">
        {providers.map((p) => (
          <div key={p.provider} className={`provider-card ${p.configured ? 'configured' : 'missing'}`}>
            <div className="provider-top">
              <div className="provider-title">
                <Cpu size={18} />
                <h3>{p.displayName}</h3>
              </div>
              <span className={`status-badge ${p.configured ? 'ok' : 'warn'}`}>
                {p.configured ? (
                  <><CheckCircle2 size={13} /> Configured</>
                ) : (
                  <><ShieldAlert size={13} /> Key Missing</>
                )}
              </span>
            </div>
            <p className="provider-hint">{p.statusMessage}</p>
            <div className="provider-actions">
              <span className="default-chip">Default: {p.defaultModel}</span>
              <button
                className="secondary-btn small"
                disabled={testingKey === `${p.provider}::${p.defaultModel}`}
                onClick={() => runConnectionTest(p.provider, p.defaultModel)}
              >
                <Activity size={14} />
                {testingKey === `${p.provider}::${p.defaultModel}` ? 'Testing…' : 'Test Connection'}
              </button>
            </div>
          </div>
        ))}
      </div>

      {testResult && (
        <div className={`test-banner ${testResult.connected ? 'ok' : 'warn'}`}>
          <b>
            {testResult.provider} / {testResult.model}:
          </b>{' '}
          {testResult.message}
          {testResult.sampleReply && (
            <div className="sample-reply">Model reply: “{testResult.sampleReply}”</div>
          )}
        </div>
      )}

      <div className="card-section">
        <h2>Available Models</h2>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Provider</th>
                <th>Model</th>
                <th>Model ID</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {models.map((m) => {
                const isSelected = m.provider === selectedProvider && m.modelId === selectedModel
                return (
                  <tr key={`${m.provider}-${m.modelId}`}>
                    <td>{m.providerLabel}</td>
                    <td>{m.displayName}</td>
                    <td><code>{m.modelId}</code></td>
                    <td>
                      <span className={`status-badge ${m.configured ? 'ok' : 'warn'}`}>
                        {m.configured ? 'Ready' : 'API Key Needed'}
                      </span>
                    </td>
                    <td className="table-actions">
                      <button
                        className={`secondary-btn small ${isSelected ? 'active-pill' : ''}`}
                        onClick={() => onSelectModel(m.provider, m.modelId)}
                      >
                        {isSelected ? 'Selected' : 'Use Now'}
                      </button>
                      <button
                        className="secondary-btn small"
                        onClick={() => onSaveDefaultModel(m.provider, m.modelId)}
                      >
                        <Star size={13} /> {m.isDefault ? 'Default' : 'Set Default'}
                      </button>
                      <button
                        className="secondary-btn small"
                        disabled={testingKey === `${m.provider}::${m.modelId}`}
                        onClick={() => runConnectionTest(m.provider, m.modelId)}
                      >
                        Test
                      </button>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      </div>

      <div className="card-section">
        <h2>Quick LLM Test Prompt ({selectedProvider} / {selectedModel})</h2>
        <div className="sandbox-row">
          <input
            type="text"
            value={sandboxPrompt}
            onChange={(e) => setSandboxPrompt(e.target.value)}
            placeholder="Enter a test prompt..."
          />
          <button className="primary" disabled={sandboxBusy} onClick={runSandboxPrompt}>
            <Send size={15} /> {sandboxBusy ? 'Sending…' : 'Send Test Prompt'}
          </button>
          <button className="secondary-btn" disabled={compareBusy} onClick={runCompare}>
            <Activity size={15} /> {compareBusy ? 'Comparing…' : 'Compare All Providers'}
          </button>
        </div>
        {sandboxError && <div className="error-banner">{sandboxError}</div>}
        {sandboxReply && (
          <div className="sandbox-output">
            <div className="msg-model-badge">
              Response from {sandboxReply.provider} / {sandboxReply.model}
            </div>
            <MarkdownRenderer content={sandboxReply.answer} />
          </div>
        )}
        {compareResults && (
          <div className="compare-grid">
            {compareResults.map((r) => (
              <div key={`${r.provider}-${r.model}`} className="compare-card">
                <div className="provider-top">
                  <b>{r.displayName} ({r.model})</b>
                  <span className={`status-badge ${r.status === 'success' ? 'ok' : 'warn'}`}>
                    {r.status === 'success' ? `${r.latencyMs} ms` : r.status}
                  </span>
                </div>
                {r.answer ? (
                  <MarkdownRenderer content={r.answer} />
                ) : (
                  <p className="provider-hint">{r.errorMessage}</p>
                )}
              </div>
            ))}
          </div>
        )}
      </div>
    </section>
  )
}
