const nf0 = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 0 })
const nf2 = new Intl.NumberFormat('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

export type StatKind = 'money' | 'pos' | 'neg' | 'int'

export function formatStat(value: number | string, kind: StatKind = 'money'): string {
  const n = Number(value) || 0
  if (kind === 'int') return nf0.format(Math.round(n))
  const abs = nf2.format(Math.abs(n))
  if (kind === 'pos') return '+¥' + abs
  if (kind === 'neg') return '-¥' + abs
  return (n < 0 ? '-¥' : '¥') + abs
}

export function toNumber(value: number | string | null | undefined): number {
  return Number(value) || 0
}

export function escapeHtml(value: unknown): string {
  return String(value ?? '').replace(/[&<>'"]/g, (c) => {
    const map: Record<string, string> = { '&': '&amp;', '<': '&lt;', '>': '&gt;', "'": '&#39;', '"': '&quot;' }
    return map[c]
  })
}

export function formatJson(value: string | null | undefined): string {
  if (!value) return '无'
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch {
    return value
  }
}

export function normalizeAmountInput(value: string): string | null {
  return value === '' ? null : value
}

/**
 * Renders the lightweight markdown subset returned by the monthly AI analysis.
 */
export function renderAnalysisHtml(markdown: string): string {
  let html = escapeHtml(markdown || '分析结果为空')
  html = html.replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
  html = html.replace(/^#{1,4}\s*(.+)$/gm, '<div class="ai-h">$1</div>')
  html = html.replace(/^- (.*)$/gm, '<div class="ai-li">$1</div>')
  html = html.replace(/\n\n+/g, '<div class="ai-gap"></div>')
  html = html.replace(/\n/g, '')
  return html
}

export function formatDate(iso: string | null | undefined): string {
  if (!iso) return '-'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return d.toLocaleDateString('zh-CN')
}
