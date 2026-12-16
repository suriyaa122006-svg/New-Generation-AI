import { useState } from 'react'
import { Check, Copy } from 'lucide-react'

const KEYWORDS = new Set([
  'public', 'private', 'protected', 'class', 'interface', 'record', 'return',
  'import', 'package', 'new', 'final', 'static', 'void', 'if', 'else', 'for',
  'while', 'try', 'catch', 'throw', 'throws', 'const', 'let', 'var', 'function',
  'async', 'await', 'export', 'default', 'from', 'def', 'SELECT', 'FROM', 'WHERE',
  'CREATE', 'TABLE', 'INSERT', 'INTO', 'VALUES', 'UPDATE', 'DELETE', 'JOIN'
])

function highlightLine(line) {
  const tokens = line.split(/(\s+|[()[\]{}.,;:=<>+\-*/]+|"[^"]*"|'[^']*'|`[^`]*`|\/\/.*$|#.*$)/g)
  return tokens.filter(Boolean).map((tok, i) => {
    if (tok.startsWith('//') || tok.startsWith('#')) {
      return <span key={i} className="tok-comment">{tok}</span>
    }
    if (tok.startsWith('"') || tok.startsWith("'") || tok.startsWith('`')) {
      return <span key={i} className="tok-string">{tok}</span>
    }
    if (KEYWORDS.has(tok)) {
      return <span key={i} className="tok-keyword">{tok}</span>
    }
    if (/^\d+(\.\d+)?$/.test(tok)) {
      return <span key={i} className="tok-number">{tok}</span>
    }
    return tok
  })
}

function CodeBlock({ lang, code }) {
  const [copied, setCopied] = useState(false)
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(code)
      setCopied(true)
      setTimeout(() => setCopied(false), 1600)
    } catch {
      // clipboard blocked
    }
  }

  const lines = code.replace(/\n$/, '').split('\n')

  return (
    <div className="code-block">
      <div className="code-head">
        <span>{lang || 'code'}</span>
        <button type="button" onClick={copy}>
          {copied ? <><Check size={13} /> Copied</> : <><Copy size={13} /> Copy</>}
        </button>
      </div>
      <pre>
        <code>
          {lines.map((l, idx) => (
            <div key={idx} className="code-line">
              {highlightLine(l)}
              {'\n'}
            </div>
          ))}
        </code>
      </pre>
    </div>
  )
}

function renderInline(text) {
  const parts = text.split(/(`[^`]+`|\*\*[^*]+\*\*|\*[^*]+\*)/g)
  return parts.map((part, idx) => {
    if (part.startsWith('`') && part.endsWith('`') && part.length > 2) {
      return <code key={idx} className="inline-code">{part.slice(1, -1)}</code>
    }
    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
      return <strong key={idx}>{part.slice(2, -2)}</strong>
    }
    if (part.startsWith('*') && part.endsWith('*') && part.length > 2) {
      return <em key={idx}>{part.slice(1, -1)}</em>
    }
    return part
  })
}

function renderTextSegment(segment, keyPrefix) {
  const lines = segment.split('\n')
  const blocks = []
  let i = 0

  while (i < lines.length) {
    const line = lines[i]
    if (!line.trim()) {
      i++
      continue
    }

    const headingMatch = line.match(/^(#{1,3})\s+(.+)$/)
    if (headingMatch) {
      const level = headingMatch[1].length
      const content = renderInline(headingMatch[2])
      if (level === 1) blocks.push(<h2 key={`${keyPrefix}-${i}`}>{content}</h2>)
      else if (level === 2) blocks.push(<h3 key={`${keyPrefix}-${i}`}>{content}</h3>)
      else blocks.push(<h4 key={`${keyPrefix}-${i}`}>{content}</h4>)
      i++
      continue
    }

    if (/^\s*[-*]\s+/.test(line)) {
      const items = []
      while (i < lines.length && /^\s*[-*]\s+/.test(lines[i])) {
        items.push(<li key={i}>{renderInline(lines[i].replace(/^\s*[-*]\s+/, ''))}</li>)
        i++
      }
      blocks.push(<ul key={`${keyPrefix}-ul-${i}`}>{items}</ul>)
      continue
    }

    if (/^\s*\d+\.\s+/.test(line)) {
      const items = []
      while (i < lines.length && /^\s*\d+\.\s+/.test(lines[i])) {
        items.push(<li key={i}>{renderInline(lines[i].replace(/^\s*\d+\.\s+/, ''))}</li>)
        i++
      }
      blocks.push(<ol key={`${keyPrefix}-ol-${i}`}>{items}</ol>)
      continue
    }

    const paraLines = []
    while (
      i < lines.length &&
      lines[i].trim() &&
      !/^(#{1,3})\s+/.test(lines[i]) &&
      !/^\s*[-*]\s+/.test(lines[i]) &&
      !/^\s*\d+\.\s+/.test(lines[i])
    ) {
      paraLines.push(lines[i])
      i++
    }
    blocks.push(
      <p key={`${keyPrefix}-p-${i}`}>
        {paraLines.map((pl, idx) => (
          <span key={idx}>
            {renderInline(pl)}
            {idx < paraLines.length - 1 ? <br /> : null}
          </span>
        ))}
      </p>
    )
  }

  return blocks
}

export default function MarkdownRenderer({ content }) {
  if (!content) return null
  const segments = content.split(/```([a-zA-Z0-9_-]*)\n([\s\S]*?)```/g)
  const output = []

  for (let i = 0; i < segments.length; i += 3) {
    const textPart = segments[i]
    if (textPart) {
      output.push(...renderTextSegment(textPart, `t-${i}`))
    }
    if (i + 2 < segments.length) {
      const lang = segments[i + 1]
      const code = segments[i + 2]
      output.push(<CodeBlock key={`c-${i}`} lang={lang} code={code} />)
    }
  }

  return <div className="markdown-body">{output}</div>
}
