export function cleanTextForSpeech(rawText) {
  if (!rawText) return ''
  return rawText
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/[*_~>-]{1,3}/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

export function pickPreferredVoice(voices, langCode) {
  if (!voices || voices.length === 0) return { voice: null, hasTamil: false }
  const isTamil = (langCode || '').toLowerCase().startsWith('ta')
  const tamilVoices = voices.filter(
    (v) =>
      v.lang?.toLowerCase().startsWith('ta') ||
      v.name?.toLowerCase().includes('tamil')
  )
  if (isTamil) {
    return {
      voice: tamilVoices[0] || null,
      hasTamil: tamilVoices.length > 0
    }
  }
  const enVoice =
    voices.find((v) => v.lang?.toLowerCase() === (langCode || 'en-in').toLowerCase()) ||
    voices.find((v) => v.lang?.toLowerCase().startsWith('en')) ||
    voices[0]
  return { voice: enVoice || null, hasTamil: tamilVoices.length > 0 }
}
