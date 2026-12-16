const API_BASE = (import.meta.env.VITE_API_URL || 'http://localhost:8080').replace(/\/$/, '')

async function parseJsonSafe(res) {
  const text = await res.text()
  if (!text) return {}
  try {
    return JSON.parse(text)
  } catch {
    return { message: text }
  }
}

async function request(path, options = {}) {
  const res = await fetch(`${API_BASE}${path}`, options)
  const data = await parseJsonSafe(res)
  if (!res.ok || data.status === 'error') {
    const err = new Error(data.message || `Request failed (${res.status})`)
    err.code = data.error || 'REQUEST_FAILED'
    err.status = res.status
    throw err
  }
  return data
}

export const api = {
  baseUrl: API_BASE,

  getHealth: () => request('/api/health'),

  getModels: () => request('/api/assistant/models'),

  testModel: (provider, model) =>
    request('/api/assistant/models/test', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ provider, model })
    }),

  compareModels: (payload) =>
    request('/api/assistant/compare', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    }),

  getPreferences: () => request('/api/assistant/preferences'),

  updatePreferences: (prefs) =>
    request('/api/assistant/preferences', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(prefs)
    }),

  sendChat: (payload) =>
    request('/api/assistant/chat', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    }),

  async streamChat(payload, { onChunk, onDone, signal }) {
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), 120000)
    const onExternalAbort = () => controller.abort()
    signal?.addEventListener('abort', onExternalAbort, { once: true })

    let res
    try {
      res = await fetch(`${API_BASE}/api/assistant/chat/stream`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
        signal: controller.signal
      })
    } catch (err) {
      clearTimeout(timer)
      if (err?.name === 'AbortError') {
        throw new Error('The AI response timed out. Please try again.')
      }
      throw err
    }

    if (!res.ok || !res.body) {
      clearTimeout(timer)
      const data = await parseJsonSafe(res)
      throw new Error(data.message || `Request failed (${res.status})`)
    }

    const reader = res.body.getReader()
    const decoder = new TextDecoder()
    let buffer = ''
    let eventName = 'message'

    const handleLine = (line) => {
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        const raw = line.slice(5).trim()
        if (!raw) return
        let parsed = {}
        try {
          parsed = JSON.parse(raw)
        } catch {
          parsed = { text: raw }
        }
        if (eventName === 'chunk' && parsed.text) {
          onChunk?.(parsed.text)
        } else if (eventName === 'done') {
          onDone?.(parsed)
        } else if (eventName === 'error') {
          throw new Error(parsed.message || 'Streaming failed')
        }
      } else if (line.trim() === '') {
        eventName = 'message'
      }
    }

    try {
      while (true) {
        const { value, done } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true })
        const lines = buffer.split(/\r?\n/)
        buffer = lines.pop() ?? ''
        for (const line of lines) {
          handleLine(line)
        }
      }
      if (buffer.trim()) {
        handleLine(buffer)
      }
    } catch (err) {
      await reader.cancel().catch(() => {})
      if (err?.name === 'AbortError') {
        throw new Error('The AI response timed out. Please try again.')
      }
      throw err
    } finally {
      clearTimeout(timer)
      signal?.removeEventListener('abort', onExternalAbort)
      reader.releaseLock()
    }
  },

  getHistory: () => request('/api/assistant/history'),

  getConversation: (sessionId) =>
    request(`/api/assistant/history/${encodeURIComponent(sessionId)}`),

  deleteConversation: (sessionId) =>
    request(`/api/assistant/history/${encodeURIComponent(sessionId)}`, {
      method: 'DELETE'
    }),

  uploadCsv: (file, { sessionId, provider, model, includeAiInsights = false } = {}) => {
    const form = new FormData()
    form.append('file', file)
    if (sessionId) form.append('sessionId', sessionId)
    if (provider) form.append('provider', provider)
    if (model) form.append('model', model)
    form.append('includeAiInsights', String(includeAiInsights))
    return request('/api/assistant/upload', {
      method: 'POST',
      body: form
    })
  },

  analyzeDataset: (payload) =>
    request('/api/assistant/analyze', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    })
}
