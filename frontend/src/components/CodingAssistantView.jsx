import { useState } from 'react'
import { Code2, Play, Sparkles, Square } from 'lucide-react'
import { api } from '../services/api.js'
import MarkdownRenderer from './MarkdownRenderer.jsx'

const TASKS = [
  { id: 'explain', labelEn: 'Explain Code', labelTa: 'Code விளக்கம்' },
  { id: 'generate', labelEn: 'Generate Code', labelTa: 'Code உருவாக்கு' },
  { id: 'debug', labelEn: 'Debug Error', labelTa: 'பிழை திருத்து' },
  { id: 'review', labelEn: 'Review & Improve', labelTa: 'மதிப்பாய்வு & மேம்படுத்து' }
]

const LANGUAGES = ['Java', 'Python', 'JavaScript', 'React', 'SQL', 'HTML / CSS']

export default function CodingAssistantView({
  sessionId,
  selectedProvider,
  selectedModel,
  language
}) {
  const [task, setTask] = useState('explain')
  const [progLang, setProgLang] = useState('Java')
  const [codeInput, setCodeInput] = useState('')
  const [notes, setNotes] = useState('')
  const [answer, setAnswer] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [abortCtrl, setAbortCtrl] = useState(null)

  const isTamil = language === 'Tamil'

  const runCodingTask = async (e) => {
    e.preventDefault()
    if ((!codeInput.trim() && !notes.trim()) || busy) return

    const taskLabel = TASKS.find((x) => x.id === task)?.labelEn || 'Code Help'
    const prompt = [
      `Coding Assistant Task: ${taskLabel} (${progLang})`,
      notes.trim() ? `Goal / Error: ${notes.trim()}` : '',
      codeInput.trim() ? `Code:\n\`\`\`${progLang.toLowerCase()}\n${codeInput.trim()}\n\`\`\`` : ''
    ].filter(Boolean).join('\n\n')

    setError('')
    setAnswer('')
    setBusy(true)
    const ctrl = new AbortController()
    setAbortCtrl(ctrl)

    try {
      await api.streamChat(
        {
          sessionId: `${sessionId}-coding`,
          prompt,
          provider: selectedProvider,
          model: selectedModel,
          language
        },
        {
          signal: ctrl.signal,
          onChunk: (chunk) => setAnswer((prev) => prev + chunk),
          onDone: (done) => {
            if (done.answer) setAnswer(done.answer)
          }
        }
      )
    } catch (err) {
      if (!ctrl.signal.aborted) {
        setError(err.message || 'Coding assistant request failed.')
      }
    } finally {
      setBusy(false)
      setAbortCtrl(null)
    }
  }

  return (
    <section className="content">
      <div className="page-head">
        <div>
          <div className="eyebrow">
            {isTamil ? 'பணியிடம் / நிரலாக்க உதவியாளர்' : 'WORKSPACE / CODING ASSISTANT'}
          </div>
          <h1>{isTamil ? 'நிரலாக்க & பிழை திருத்த உதவியாளர்' : 'Coding Assistant'}</h1>
          <p className="subtitle">
            {isTamil
              ? 'Java, Python, JavaScript, React, SQL மற்றும் HTML/CSS code-களை விளக்க, உருவாக்க, அல்லது பிழை திருத்த பயன்படுத்துங்கள்.'
              : 'Explain, generate, debug, review, and improve code in Java, Python, JavaScript, React, SQL, and HTML/CSS.'}
          </p>
        </div>
      </div>

      <form className="card-section" onSubmit={runCodingTask}>
        <div className="coding-controls">
          <div className="form-group">
            <label>{isTamil ? 'செயல்' : 'Task'}</label>
            <div className="chip-row">
              {TASKS.map((item) => (
                <button
                  type="button"
                  key={item.id}
                  className={`secondary-btn small ${task === item.id ? 'active-pill' : ''}`}
                  onClick={() => setTask(item.id)}
                >
                  {isTamil ? item.labelTa : item.labelEn}
                </button>
              ))}
            </div>
          </div>

          <div className="form-group">
            <label>{isTamil ? 'நிரலாக்க மொழி' : 'Language'}</label>
            <select value={progLang} onChange={(e) => setProgLang(e.target.value)}>
              {LANGUAGES.map((l) => (
                <option key={l} value={l}>{l}</option>
              ))}
            </select>
          </div>
        </div>

        <div className="form-group">
          <label>{isTamil ? 'விளக்கம் அல்லது Error Message' : 'What do you need? (or paste error message)'}</label>
          <input
            type="text"
            className="text-input"
            value={notes}
            onChange={(e) => setNotes(e.target.value)}
            placeholder={isTamil ? 'எ.கா: NullPointerException எதனால் வருகிறது? அல்லது login API எழுதுக...' : 'e.g., Explain this loop, or write a Spring Boot REST controller...'}
          />
        </div>

        <div className="form-group">
          <label>{isTamil ? 'Code (விருப்பம்)' : 'Code Snippet (optional)'}</label>
          <textarea
            className="code-textarea"
            rows={7}
            value={codeInput}
            onChange={(e) => setCodeInput(e.target.value)}
            placeholder={isTamil ? 'உங்கள் code-ஐ இங்கே paste செய்யவும்...' : 'Paste your code here...'}
          />
        </div>

        <div className="history-actions">
          {busy ? (
            <button type="button" className="secondary-btn" onClick={() => abortCtrl?.abort()}>
              <Square size={14} /> {isTamil ? 'நிறுத்து' : 'Stop'}
            </button>
          ) : (
            <button type="submit" className="primary" disabled={!codeInput.trim() && !notes.trim()}>
              <Play size={14} /> {isTamil ? 'AI-யிடம் கேள்' : 'Run Coding Assistant'}
            </button>
          )}
        </div>
      </form>

      {error && <div className="error-banner">{error}</div>}

      {answer && (
        <div className="card-section">
          <div className="message-meta">
            <b><Sparkles size={14} /> {selectedProvider} / {selectedModel}</b>
            <span className="msg-model-badge"><Code2 size={12} /> {progLang}</span>
          </div>
          <MarkdownRenderer content={answer} />
        </div>
      )}
    </section>
  )
}
