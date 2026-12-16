import { useCallback, useEffect, useRef, useState } from 'react'
import { Bot, Check, Copy, Mic, MicOff, Pause, Play, RotateCcw, Send, Sparkles, Square, Volume2 } from 'lucide-react'
import MarkdownRenderer from './MarkdownRenderer.jsx'
import { cleanTextForSpeech, pickPreferredVoice } from '../utils/voiceUtils.js'

const STARTERS = [
  'Explain Spring Boot REST APIs in simple English',
  'Write a Java method to reverse a string with explanation',
  'Explain what Artificial Intelligence is in Tamil and English',
  'Give me a 5-step study plan to master React and SQL'
]

export default function ChatView({
  messages,
  prompt,
  setPrompt,
  busy,
  error,
  onSend,
  onStop,
  onRegenerate,
  selectedProvider,
  selectedModel,
  modelsData,
  onSelectModel,
  voiceLang,
  voiceEnabled,
  t
}) {
  const [listening, setListening] = useState(false)
  const [speakingIndex, setSpeakingIndex] = useState(null)
  const [paused, setPaused] = useState(false)
  const [voiceMode, setVoiceMode] = useState(false)
  const [speechRate, setSpeechRate] = useState(1)
  const [speechVolume, setSpeechVolume] = useState(1)
  const [voices, setVoices] = useState([])
  const [copiedIndex, setCopiedIndex] = useState(null)
  const [voiceNotice, setVoiceNotice] = useState('')
  const recognitionRef = useRef(null)
  const messagesEndRef = useRef(null)
  const wasBusyRef = useRef(false)

  useEffect(() => {
    if (!('speechSynthesis' in window)) return
    const loadVoices = () => setVoices(window.speechSynthesis.getVoices() || [])
    loadVoices()
    window.speechSynthesis.addEventListener?.('voiceschanged', loadVoices)
    return () => window.speechSynthesis.removeEventListener?.('voiceschanged', loadVoices)
  }, [])

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages, busy])

  useEffect(() => {
    return () => {
      recognitionRef.current?.stop?.()
      window.speechSynthesis?.cancel?.()
    }
  }, [])

  const toggleListen = () => {
    setVoiceNotice('')
    if (listening) {
      recognitionRef.current?.stop?.()
      setListening(false)
      return
    }
    const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
    if (!SpeechRecognition) {
      setVoiceNotice(t.chat.voiceUnsupported)
      return
    }

    try {
      const recognition = new SpeechRecognition()
      recognition.lang = voiceLang || 'en-IN'
      recognition.interimResults = true
      recognition.continuous = false

      recognition.onstart = () => setListening(true)
      recognition.onresult = (event) => {
        const transcript = Array.from(event.results)
          .map((r) => r[0].transcript)
          .join(' ')
        setPrompt(transcript)
      }
      recognition.onerror = (event) => {
        setListening(false)
        if (event.error === 'not-allowed') {
          setVoiceNotice(t.chat.voiceDenied)
        } else {
          setVoiceNotice(`Voice input error: ${event.error || 'please try again'}.`)
        }
      }
      recognition.onend = () => setListening(false)

      recognitionRef.current = recognition
      recognition.start()
    } catch {
      setListening(false)
      setVoiceNotice('Could not start microphone input. Check browser permissions.')
    }
  }

  const speakText = useCallback((text, idx) => {
    setVoiceNotice('')
    if (!('speechSynthesis' in window)) {
      setVoiceNotice(t.chat.speakUnsupported)
      return
    }
    const clean = cleanTextForSpeech(text)
    if (!clean) return

    const { voice, hasTamil } = pickPreferredVoice(voices, voiceLang)
    if ((voiceLang || '').toLowerCase().startsWith('ta') && !hasTamil) {
      setVoiceNotice(t.chat.noTamilVoice)
      return
    }

    window.speechSynthesis.cancel()
    const utterance = new SpeechSynthesisUtterance(clean)
    utterance.lang = voiceLang || 'en-IN'
    if (voice) utterance.voice = voice
    utterance.rate = speechRate
    utterance.volume = speechVolume
    utterance.onend = () => {
      setSpeakingIndex(null)
      setPaused(false)
    }
    utterance.onerror = () => {
      setSpeakingIndex(null)
      setPaused(false)
    }
    setPaused(false)
    setSpeakingIndex(idx)
    window.speechSynthesis.speak(utterance)
  }, [speechRate, speechVolume, t.chat.noTamilVoice, t.chat.speakUnsupported, voiceLang, voices])

  useEffect(() => {
    if (wasBusyRef.current && !busy && voiceMode && voiceEnabled && messages.length > 0) {
      const lastIdx = messages.length - 1
      const last = messages[lastIdx]
      if (last?.role === 'assistant' && last.content) {
        speakText(last.content, lastIdx)
      }
    }
    wasBusyRef.current = busy
  }, [busy, messages, speakText, voiceEnabled, voiceMode])

  const toggleSpeak = (text, idx) => {
    if (speakingIndex === idx) {
      window.speechSynthesis.cancel()
      setSpeakingIndex(null)
      setPaused(false)
      return
    }
    speakText(text, idx)
  }

  const togglePauseResume = () => {
    if (!('speechSynthesis' in window) || speakingIndex === null) return
    if (paused) {
      window.speechSynthesis.resume()
      setPaused(false)
    } else {
      window.speechSynthesis.pause()
      setPaused(true)
    }
  }

  const copyMessage = async (text, idx) => {
    try {
      await navigator.clipboard.writeText(text)
      setCopiedIndex(idx)
      setTimeout(() => setCopiedIndex(null), 1500)
    } catch {
      // ignore
    }
  }

  const allModels = modelsData?.models || []
  const currentModelValue = `${selectedProvider}::${selectedModel}`

  return (
    <section className="chat-area">
      <div className="chat-toolbar">
        <div className="voice-toolbar">
          <button
            type="button"
            className={`secondary-btn small ${voiceMode ? 'active-pill' : ''}`}
            onClick={() => setVoiceMode((v) => !v)}
          >
            <Volume2 size={14} /> {voiceMode ? t.chat.voiceModeOn : t.chat.voiceModeOff}
          </button>
          {voiceMode && (
            <div className="voice-sliders">
              <label>
                {t.chat.speed}: {speechRate}x
                <input
                  type="range"
                  min="0.75"
                  max="1.5"
                  step="0.25"
                  value={speechRate}
                  onChange={(e) => setSpeechRate(Number(e.target.value))}
                />
              </label>
              <label>
                {t.chat.volume}: {Math.round(speechVolume * 100)}%
                <input
                  type="range"
                  min="0.2"
                  max="1"
                  step="0.1"
                  value={speechVolume}
                  onChange={(e) => setSpeechVolume(Number(e.target.value))}
                />
              </label>
            </div>
          )}
        </div>
        <div className="model-select-wrap">
          <label htmlFor="chat-model-select">{t.chat.activeModel}</label>
          <select
            id="chat-model-select"
            value={currentModelValue}
            onChange={(e) => {
              const [prov, mod] = e.target.value.split('::')
              onSelectModel(prov, mod)
            }}
          >
            {allModels.length > 0 ? (
              allModels.map((m) => (
                <option key={`${m.provider}::${m.modelId}`} value={`${m.provider}::${m.modelId}`}>
                  {m.providerLabel} — {m.displayName} {m.configured ? '●' : '(key needed)'}
                </option>
              ))
            ) : (
              <option value="gemini::gemini-3.5-flash-lite">Google Gemini — Gemini 3.5 Flash-Lite</option>
            )}
          </select>
        </div>
      </div>

      {messages.length === 0 ? (
        <div className="welcome">
          <div className="hero-icon">
            <Bot size={30} />
          </div>
          <div className="eyebrow">{t.chat.eyebrow}</div>
          <h1>
            {t.chat.heroTitle1}
            <br />
            <em>{t.chat.heroTitle2}</em>
          </h1>
          <p>{t.chat.heroSub}</p>
          <div className="suggestions">
            {t.chat.starters.map((s) => (
              <button key={s} onClick={() => onSend(s)}>
                {s} <span>↗</span>
              </button>
            ))}
          </div>
        </div>
      ) : (
        <div className="messages">
          {messages.map((m, i) => (
            <div className={`message ${m.role}`} key={i}>
              <div className="message-avatar">
                {m.role === 'assistant' ? <Sparkles size={16} /> : t.chat.you}
              </div>
              <div className="message-body">
                <div className="message-meta">
                  <b>{m.role === 'assistant' ? t.chat.assistantName : t.chat.you}</b>
                  {m.role === 'assistant' && m.model && (
                    <span className="msg-model-badge">
                      {m.provider} / {m.model}
                    </span>
                  )}
                </div>

                {m.role === 'assistant' ? (
                  <MarkdownRenderer content={m.content} />
                ) : (
                  <p className="user-text">{m.content}</p>
                )}

                {m.role === 'assistant' && m.content && (
                  <div className="msg-actions">
                    {voiceEnabled && (
                      <>
                        <button className="action-chip" onClick={() => toggleSpeak(m.content, i)}>
                          {speakingIndex === i ? (
                            <><Square size={12} /> {t.chat.stop}</>
                          ) : (
                            <><Volume2 size={13} /> {t.chat.listen}</>
                          )}
                        </button>
                        {speakingIndex === i && (
                          <button className="action-chip" onClick={togglePauseResume}>
                            {paused ? (
                              <><Play size={12} /> {t.chat.resume}</>
                            ) : (
                              <><Pause size={12} /> {t.chat.pause}</>
                            )}
                          </button>
                        )}
                      </>
                    )}
                    <button className="action-chip" onClick={() => copyMessage(m.content, i)}>
                      {copiedIndex === i ? (
                        <><Check size={13} /> {t.chat.copied}</>
                      ) : (
                        <><Copy size={13} /> {t.chat.copy}</>
                      )}
                    </button>
                    {i === messages.length - 1 && !busy && (
                      <button className="action-chip" onClick={onRegenerate}>
                        <RotateCcw size={13} /> {t.chat.regenerate}
                      </button>
                    )}
                  </div>
                )}
              </div>
            </div>
          ))}
          {busy && (
            <div className="typing">
              <span></span>
              <span></span>
              <span></span> {t.chat.generating}
            </div>
          )}
          <div ref={messagesEndRef} />
        </div>
      )}

      {(error || voiceNotice) && (
        <div className="error-banner">{error || voiceNotice}</div>
      )}

      <div className="composer-wrap">
        <div className={`composer ${listening ? 'listening' : ''}`}>
          <textarea
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault()
                onSend()
              }
            }}
            placeholder={
              listening
                ? t.chat.listeningPlaceholder
                : t.chat.placeholder
            }
            rows={1}
          />
          <div className="composer-actions">
            <button
              type="button"
              className={listening ? 'mic-active' : ''}
              title={listening ? t.chat.voiceStop : t.chat.voiceStart}
              onClick={toggleListen}
            >
              {listening ? <MicOff size={17} /> : <Mic size={17} />}
            </button>
            {busy ? (
              <button
                type="button"
                className="send"
                title={t.chat.stopGenerating}
                onClick={onStop}
              >
                <Square size={15} />
              </button>
            ) : (
              <button
                type="button"
                className="send"
                title={t.chat.send}
                disabled={!prompt.trim()}
                onClick={() => onSend()}
              >
                <Send size={17} />
              </button>
            )}
          </div>
        </div>
        <small>{t.chat.footerNote}</small>
      </div>
    </section>
  )
}
