import { useCallback, useEffect, useRef, useState } from 'react'
import { Menu } from 'lucide-react'
import { api } from './services/api.js'
import { getTranslations, STORAGE_KEY } from './i18n/translations.js'
import Sidebar from './components/Sidebar.jsx'
import ChatView from './components/ChatView.jsx'
import CodingAssistantView from './components/CodingAssistantView.jsx'
import ModelsView from './components/ModelsView.jsx'
import DataAnalystView from './components/DataAnalystView.jsx'
import HistoryView from './components/HistoryView.jsx'
import SettingsView from './components/SettingsView.jsx'

const newSession = () => globalThis.crypto?.randomUUID?.() || `session-${Date.now()}`

export default function App() {
    const [sessionId, setSessionId] = useState(newSession)
    const [mode, setMode] = useState('chat')
    const [messages, setMessages] = useState([])
    const [prompt, setPrompt] = useState('')
    const [busy, setBusy] = useState(false)
    const [error, setError] = useState('')
    const [mobileOpen, setMobileOpen] = useState(false)

    const [health, setHealth] = useState(null)
    const [modelsData, setModelsData] = useState(null)
    const [preferences, setPreferences] = useState(null)
    const [historyList, setHistoryList] = useState([])
    const [selectedProvider, setSelectedProvider] = useState('gemini')
    const [selectedModel, setSelectedModel] = useState('gemini-3.5-flash-lite')
    const [language, setLanguage] = useState(() => {
        try {
            const saved = localStorage.getItem(STORAGE_KEY)
            return saved === 'Tamil' ? 'Tamil' : 'English'
        } catch {
            return 'English'
        }
    })
    const [voiceLang, setVoiceLang] = useState(() => (language === 'Tamil' ? 'ta-IN' : 'en-IN'))
    const [theme, setTheme] = useState(() => {
        try {
            return localStorage.getItem('ngai_theme') === 'light' ? 'light' : 'dark'
        } catch {
            return 'dark'
        }
    })
    const streamAbortRef = useRef(null)
    const t = getTranslations(language)

    useEffect(() => {
        document.documentElement.dataset.theme = theme
        try {
            localStorage.setItem('ngai_theme', theme)
        } catch {
            // ignore
        }
    }, [theme])

    const toggleTheme = () => setTheme((prev) => (prev === 'light' ? 'dark' : 'light'))

    const handleLanguageChange = (nextLang) => {
        const normalized = nextLang === 'Tamil' ? 'Tamil' : 'English'
        setLanguage(normalized)
        setVoiceLang(normalized === 'Tamil' ? 'ta-IN' : 'en-IN')
        try {
            localStorage.setItem(STORAGE_KEY, normalized)
        } catch {
            // ignore storage errors
        }
    }

    const refreshBootstrap = useCallback(async () => {
        try {
            const [h, m, p, hist] = await Promise.allSettled([
                api.getHealth(),
                api.getModels(),
                api.getPreferences(),
                api.getHistory()
            ])
            if (h.status === 'fulfilled') setHealth(h.value)
            if (m.status === 'fulfilled') {
                setModelsData(m.value)
                setSelectedProvider(m.value.defaultProvider || 'gemini')
                setSelectedModel(m.value.defaultModel || 'gemini-3.5-flash-lite')
            }
            if (p.status === 'fulfilled') {
                setPreferences(p.value)
            }
            if (hist.status === 'fulfilled') {
                setHistoryList(hist.value)
            }
        } catch {
            // handled per state
        }
    }, [])

    useEffect(() => {
        refreshBootstrap()
    }, [refreshBootstrap])

    const refreshHistory = useCallback(async () => {
        try {
            const list = await api.getHistory()
            setHistoryList(list)
        } catch {
            // ignore if backend offline
        }
    }, [])

    const startNewChat = () => {
        setSessionId(newSession())
        setMessages([])
        setPrompt('')
        setError('')
        setMode('chat')
    }

    const openConversation = async (id) => {
        setError('')
        try {
            const detail = await api.getConversation(id)
            setSessionId(detail.sessionId)
            setMessages(
                (detail.messages || []).map((m) => ({
                    role: m.role,
                    content: m.content,
                    provider: m.provider,
                    model: m.model
                }))
            )
            if (detail.provider) setSelectedProvider(detail.provider)
            if (detail.model) setSelectedModel(detail.model)
            setMode('chat')
        } catch (e) {
            setError(e.message || 'Could not load conversation.')
        }
    }

    const deleteConversation = async (id) => {
        try {
            await api.deleteConversation(id)
            setHistoryList((prev) => prev.filter((c) => c.sessionId !== id))
            if (id === sessionId) {
                startNewChat()
            }
        } catch (e) {
            setError(e.message || 'Could not delete conversation.')
        }
    }

    const stopGenerating = () => {
        streamAbortRef.current?.abort()
        streamAbortRef.current = null
        setBusy(false)
    }

    const sendMessage = async (text = prompt, { skipUserAppend = false } = {}) => {
        const clean = text.trim()
        if (!clean || busy) return
        setError('')
        if (!skipUserAppend) {
            setMessages((prev) => [...prev, { role: 'user', content: clean }])
            setPrompt('')
        }
        setBusy(true)
        const abortController = new AbortController()
        streamAbortRef.current = abortController

        try {
            if (selectedProvider === 'gemini') {
                setMessages((prev) => [
                    ...prev,
                    { role: 'assistant', content: '', provider: selectedProvider, model: selectedModel }
                ])
                await api.streamChat(
                    {
                        sessionId,
                        prompt: clean,
                        provider: selectedProvider,
                        model: selectedModel,
                        language
                    },
                    {
                        signal: abortController.signal,
                        onChunk: (chunk) => {
                            setMessages((prev) => {
                                const updated = [...prev]
                                const last = updated[updated.length - 1]
                                if (last && last.role === 'assistant') {
                                    updated[updated.length - 1] = { ...last, content: last.content + chunk }
                                }
                                return updated
                            })
                        },
                        onDone: (done) => {
                            setMessages((prev) => {
                                const updated = [...prev]
                                const last = updated[updated.length - 1]
                                if (last && last.role === 'assistant') {
                                    updated[updated.length - 1] = {
                                        ...last,
                                        content: done.answer || last.content,
                                        provider: done.provider || selectedProvider,
                                        model: done.model || selectedModel
                                    }
                                }
                                return updated
                            })
                        }
                    }
                )
            } else {
                const res = await api.sendChat({
                    sessionId,
                    prompt: clean,
                    provider: selectedProvider,
                    model: selectedModel,
                    language
                })
                setMessages((prev) => [
                    ...prev,
                    {
                        role: 'assistant',
                        content: res.answer,
                        provider: res.provider,
                        model: res.model
                    }
                ])
            }
            refreshHistory()
        } catch (e) {
            if (abortController.signal.aborted) {
                return
            }
            setMessages((prev) => {
                const last = prev[prev.length - 1]
                if (last && last.role === 'assistant' && !last.content) {
                    return prev.slice(0, -1)
                }
                return prev
            })
            setError(e.message || 'Could not reach the backend server.')
        } finally {
            if (streamAbortRef.current === abortController) {
                streamAbortRef.current = null
            }
            setBusy(false)
        }
    }

    const regenerateLast = () => {
        if (busy || messages.length === 0) return
        const lastUser = [...messages].reverse().find((m) => m.role === 'user')
        if (!lastUser) return
        setMessages((prev) => {
            const last = prev[prev.length - 1]
            return last?.role === 'assistant' ? prev.slice(0, -1) : prev
        })
        sendMessage(lastUser.content, { skipUserAppend: true })
    }

    const saveDefaultModel = async (provider, model) => {
        const nextPrefs = {
            defaultProvider: provider,
            defaultModel: model,
            responseLanguage: preferences?.responseLanguage || 'English',
            systemStyle: preferences?.systemStyle || 'balanced',
            voiceEnabled: preferences?.voiceEnabled ?? true
        }
        const saved = await api.updatePreferences(nextPrefs)
        setPreferences(saved)
        setSelectedProvider(provider)
        setSelectedModel(model)
        const freshModels = await api.getModels()
        setModelsData(freshModels)
    }

    const savePreferences = async (nextPrefs) => {
        const saved = await api.updatePreferences(nextPrefs)
        setPreferences(saved)
        setSelectedProvider(saved.defaultProvider)
        setSelectedModel(saved.defaultModel)
        const freshModels = await api.getModels()
        setModelsData(freshModels)
    }

    return (
        <div className="app-shell">
            <div style={{
                position: 'fixed', top: 0, left: 0, right: 0, zIndex: 9999,
                background: '#dc2626', color: '#ffffff', textAlign: 'center',
                padding: '6px 12px', fontWeight: 700, fontSize: '13px', letterSpacing: '0.5px'
            }}>
                NEW GENERATION AI - ACTIVE FRONTEND TEST
            </div>
            <Sidebar
                mode={mode}
                setMode={setMode}
                onNewChat={startNewChat}
                historyList={historyList}
                activeSessionId={sessionId}
                onSelectConversation={openConversation}
                onDeleteConversation={deleteConversation}
                mobileOpen={mobileOpen}
                onCloseMobile={() => setMobileOpen(false)}
                health={health}
                t={t}
                theme={theme}
                onToggleTheme={toggleTheme}
            />

            <main className="main">
                <header className="topbar">
                    <button
                        className="mobile-brand"
                        onClick={() => setMobileOpen(true)}
                        aria-label="Open menu"
                    >
                        <Menu size={18} /> New Generation AI
                    </button>

                    <div className="topbar-right">
                        <div className="lang-toggle" role="group" aria-label="Language toggle">
                            <button
                                type="button"
                                className={language === 'Tamil' ? 'active' : ''}
                                aria-pressed={language === 'Tamil'}
                                onClick={() => handleLanguageChange('Tamil')}
                            >
                                தமிழ்
                            </button>
                            <button
                                type="button"
                                className={language === 'English' ? 'active' : ''}
                                aria-pressed={language === 'English'}
                                onClick={() => handleLanguageChange('English')}
                            >
                                English
                            </button>
                        </div>
                        <div className="model-pill">
                            <span className={`online-dot ${health ? 'up' : 'down'}`}></span>
                            {selectedProvider} / {selectedModel}
                        </div>
                    </div>
                </header>

                {mode === 'chat' && (
                    <ChatView
                        messages={messages}
                        prompt={prompt}
                        setPrompt={setPrompt}
                        busy={busy}
                        error={error}
                        onSend={sendMessage}
                        onStop={stopGenerating}
                        onRegenerate={regenerateLast}
                        selectedProvider={selectedProvider}
                        selectedModel={selectedModel}
                        modelsData={modelsData}
                        onSelectModel={(p, m) => {
                            setSelectedProvider(p)
                            setSelectedModel(m)
                        }}
                        voiceLang={voiceLang}
                        voiceEnabled={preferences?.voiceEnabled ?? true}
                        t={t}
                    />
                )}

                {mode === 'coding' && (
                    <CodingAssistantView
                        sessionId={sessionId}
                        selectedProvider={selectedProvider}
                        selectedModel={selectedModel}
                        language={language}
                    />
                )}

                {mode === 'models' && (
                    <ModelsView
                        modelsData={modelsData}
                        preferences={preferences}
                        selectedProvider={selectedProvider}
                        selectedModel={selectedModel}
                        onSelectModel={(p, m) => {
                            setSelectedProvider(p)
                            setSelectedModel(m)
                        }}
                        onRefreshModels={refreshBootstrap}
                        onSaveDefaultModel={saveDefaultModel}
                        t={t}
                        language={language}
                    />
                )}

                {mode === 'analytics' && (
                    <DataAnalystView
                        sessionId={sessionId}
                        selectedProvider={selectedProvider}
                        selectedModel={selectedModel}
                        language={language}
                        t={t}
                    />
                )}

                {mode === 'history' && (
                    <HistoryView
                        historyList={historyList}
                        onOpenConversation={openConversation}
                        onDeleteConversation={deleteConversation}
                        onRefresh={refreshHistory}
                        t={t}
                    />
                )}

                {mode === 'settings' && (
                    <SettingsView
                        preferences={preferences}
                        modelsData={modelsData}
                        health={health}
                        voiceLang={voiceLang}
                        setVoiceLang={setVoiceLang}
                        onSavePreferences={savePreferences}
                        onRefreshHealth={refreshBootstrap}
                        t={t}
                    />
                )}
            </main>
        </div>
    )
}
