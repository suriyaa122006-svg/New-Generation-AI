import { useRef, useState } from 'react'
import { BarChart3, Download, Paperclip, Send, Sparkles } from 'lucide-react'
import { api } from '../services/api.js'
import MarkdownRenderer from './MarkdownRenderer.jsx'

function MiniBarChart({ title, items, unit = '', accent = '#7188ed' }) {
  if (!items || items.length === 0) return null
  const maxVal = Math.max(...items.map((i) => Math.abs(i.value)), 1)

  return (
    <div className="chart-card">
      <h3>{title}</h3>
      <div className="chart-bars">
        {items.map((item) => {
          const pct = Math.max(4, Math.round((Math.abs(item.value) / maxVal) * 100))
          return (
            <div key={item.label} className="chart-row">
              <div className="chart-label" title={item.label}>{item.label}</div>
              <div className="chart-track">
                <div className="chart-fill" style={{ width: `${pct}%`, background: accent }} />
              </div>
              <div className="chart-val">{item.value}{unit}</div>
            </div>
          )
        })}
      </div>
    </div>
  )
}

export default function DataAnalystView({
  sessionId,
  selectedProvider,
  selectedModel,
  language,
  t
}) {
  const fileRef = useRef(null)
  const [analysis, setAnalysis] = useState(null)
  const [previewMode, setPreviewMode] = useState('cleaned')
  const [question, setQuestion] = useState('')
  const [uploading, setUploading] = useState(false)
  const [analyzing, setAnalyzing] = useState(false)
  const [aiInsights, setAiInsights] = useState('')
  const [aiMeta, setAiMeta] = useState(null)
  const [error, setError] = useState('')

  const handleFile = async (file) => {
    if (!file) return
    if (!file.name.toLowerCase().endsWith('.csv')) {
      setError('Please choose a valid .csv file.')
      return
    }
    setError('')
    setUploading(true)
    setAiInsights('')
    setAiMeta(null)
    try {
      const res = await api.uploadCsv(file, {
        sessionId,
        provider: selectedProvider,
        model: selectedModel,
        includeAiInsights: false
      })
      setAnalysis(res)
    } catch (e) {
      setError(e.message || 'Failed to upload and profile CSV.')
    } finally {
      setUploading(false)
    }
  }

  const runAiInsights = async () => {
    if (!analysis || analyzing) return
    setError('')
    setAnalyzing(true)
    try {
      const res = await api.analyzeDataset({
        sessionId,
        datasetId: analysis.datasetId,
        fileName: analysis.fileName,
        rowCount: analysis.rowCount,
        columns: analysis.columns,
        statsSummary: analysis.statsSummary,
        sampleRows: analysis.cleanedPreview,
        question: question.trim() || null,
        provider: selectedProvider,
        model: selectedModel,
        language
      })
      setAiInsights(res.insights)
      setAiMeta({ provider: res.provider, model: res.model })
    } catch (e) {
      setError(e.message || 'AI analysis failed.')
    } finally {
      setAnalyzing(false)
    }
  }

  const downloadReport = () => {
    if (!analysis) return
    const lines = [
      `# New Generation AI - Data Analysis Report`,
      `File: ${analysis.fileName}`,
      `Clean Rows: ${analysis.rowCount} (Duplicates removed: ${analysis.duplicateRowsRemoved})`,
      `Columns: ${analysis.columnCount}`,
      `Missing Cells: ${analysis.totalMissingCells}`,
      '',
      '## KPIs',
      ...analysis.kpis.map((k) => `- **${k.label}:** ${k.value} (${k.detail})`),
      '',
      '## Column Statistics',
      ...analysis.columnStats.map(
        (c) =>
          `- **${c.name}** (${c.type}): nonNull=${c.nonNullCount}, missing=${c.missingCount} (${c.missingPercent}%), unique=${c.uniqueCount}` +
          (c.type === 'numeric'
            ? `, min=${c.min}, max=${c.max}, mean=${c.mean}, median=${c.median}, stdDev=${c.stdDev}`
            : `, top=${c.topValues}`)
      ),
      '',
      '## AI Insights',
      aiInsights || 'No AI insights generated yet.'
    ]
    const blob = new Blob([lines.join('\n')], { type: 'text/markdown;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `${analysis.fileName.replace(/\.csv$/i, '')}-report.md`
    a.click()
    URL.revokeObjectURL(url)
  }

  const previewRows = analysis
    ? previewMode === 'raw'
      ? analysis.rawPreview
      : analysis.cleanedPreview
    : []

  const numericChartItems = (analysis?.columnStats || [])
    .filter((c) => c.type === 'numeric' && c.mean != null)
    .slice(0, 6)
    .map((c) => ({ label: c.name, value: c.mean }))

  const missingChartItems = (analysis?.columnStats || [])
    .filter((c) => c.missingCount > 0)
    .slice(0, 6)
    .map((c) => ({ label: c.name, value: c.missingPercent }))

  return (
    <section className="content analytics">
      <div className="page-head">
        <div>
          <div className="eyebrow">{t.analytics.eyebrow}</div>
          <h1>{t.analytics.title}</h1>
          <p className="subtitle">{t.analytics.subtitle}</p>
        </div>
        {analysis && (
          <button className="secondary-btn" onClick={downloadReport}>
            <Download size={15} /> {t.analytics.downloadReport}
          </button>
        )}
      </div>

      <button
        className="upload-card"
        onClick={() => fileRef.current?.click()}
        disabled={uploading}
      >
        <Paperclip size={22} />
        <b>{uploading ? t.analytics.uploading : t.analytics.uploadTitle}</b>
        <span>{t.analytics.uploadHint}</span>
      </button>
      <input
        ref={fileRef}
        type="file"
        accept=".csv,text/csv"
        hidden
        onChange={(e) => {
          handleFile(e.target.files?.[0])
          e.target.value = ''
        }}
      />

      {error && <div className="error-banner">{error}</div>}

      {analysis && (
        <div className="data-stack">
          <div className="data-card">
            <div className="data-heading">
              <b>{analysis.fileName}</b>
              <span>
                {analysis.rowCount} clean rows · {analysis.columnCount} columns · {analysis.duplicateRowsRemoved} duplicate(s) removed
              </span>
            </div>

            <div className="stats-grid">
              {analysis.kpis.map((kpi) => (
                <div key={kpi.label} className="stat-box">
                  <small>{kpi.label}</small>
                  <strong>{kpi.value}</strong>
                  <span>{kpi.detail}</span>
                </div>
              ))}
            </div>

            <div className="charts-grid">
              <MiniBarChart
                title="Numeric Column Averages (Mean)"
                items={numericChartItems}
                accent="#7188ed"
              />
              <MiniBarChart
                title="Missing Values by Column (%)"
                items={missingChartItems}
                unit="%"
                accent="#e6678f"
              />
            </div>

            <div className="preview-header">
              <h3>Data Preview (First {previewRows.length} rows)</h3>
              <div className="toggle-group">
                <button
                  className={previewMode === 'cleaned' ? 'active' : ''}
                  onClick={() => setPreviewMode('cleaned')}
                >
                  Cleaned
                </button>
                <button
                  className={previewMode === 'raw' ? 'active' : ''}
                  onClick={() => setPreviewMode('raw')}
                >
                  Raw
                </button>
              </div>
            </div>

            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    {analysis.columns.map((c) => (
                      <th key={c}>{c}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {previewRows.map((r, i) => (
                    <tr key={i}>
                      {analysis.columns.map((c) => (
                        <td key={c}>{r[c] === '' ? <em className="missing-cell">missing</em> : String(r[c] ?? '')}</td>
                      ))}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <h3>Column Profiling & Descriptive Statistics</h3>
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Column</th>
                    <th>Type</th>
                    <th>Non-Null</th>
                    <th>Missing</th>
                    <th>Unique</th>
                    <th>Min / Max</th>
                    <th>Mean / Median</th>
                    <th>Std Dev</th>
                    <th>Top Values</th>
                  </tr>
                </thead>
                <tbody>
                  {analysis.columnStats.map((s) => (
                    <tr key={s.name}>
                      <td><b>{s.name}</b></td>
                      <td>{s.type}</td>
                      <td>{s.nonNullCount}</td>
                      <td>{s.missingCount} ({s.missingPercent}%)</td>
                      <td>{s.uniqueCount}</td>
                      <td>{s.type === 'numeric' ? `${s.min} / ${s.max}` : '—'}</td>
                      <td>{s.type === 'numeric' ? `${s.mean} / ${s.median}` : '—'}</td>
                      <td>{s.type === 'numeric' ? s.stdDev : '—'}</td>
                      <td>{s.topValues}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          <div className="data-card">
            <div className="data-heading">
              <b><Sparkles size={16} /> Ask AI Data Analyst ({selectedProvider} / {selectedModel})</b>
              <span>Grounded strictly in your uploaded CSV statistics</span>
            </div>
            <div className="sandbox-row">
              <input
                type="text"
                value={question}
                onChange={(e) => setQuestion(e.target.value)}
                placeholder="Optional question (e.g., Which column has quality issues or strongest growth?)..."
              />
              <button className="primary" disabled={analyzing} onClick={runAiInsights}>
                <BarChart3 size={15} /> {analyzing ? 'Analyzing…' : 'Generate AI Insights'} <Send size={14} />
              </button>
            </div>
            {aiInsights && (
              <div className="sandbox-output">
                {aiMeta && (
                  <div className="msg-model-badge">
                    Insights by {aiMeta.provider} / {aiMeta.model}
                  </div>
                )}
                <MarkdownRenderer content={aiInsights} />
              </div>
            )}
          </div>
        </div>
      )}
    </section>
  )
}
