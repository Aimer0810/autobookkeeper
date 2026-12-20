import { describe, expect, it } from 'vitest'
import {
  escapeHtml,
  formatDate,
  formatJson,
  formatStat,
  normalizeAmountInput,
  renderAnalysisHtml,
  toNumber
} from '@/utils/format'

describe('formatStat', () => {
  it('formats money with a negative sign before the currency symbol', () => {
    expect(formatStat(-1427.77, 'money')).toBe('-¥1,427.77')
    expect(formatStat(0, 'money')).toBe('¥0.00')
  })

  it('formats income and expense kinds explicitly', () => {
    expect(formatStat(285.8, 'pos')).toBe('+¥285.80')
    expect(formatStat(1713.569, 'neg')).toBe('-¥1,713.57')
  })

  it('formats integers without decimals', () => {
    expect(formatStat(217, 'int')).toBe('217')
  })

  it('coerces strings and invalid values', () => {
    expect(formatStat('19.9', 'money')).toBe('¥19.90')
    expect(formatStat('not-a-number', 'money')).toBe('¥0.00')
    expect(toNumber(null)).toBe(0)
  })
})

describe('renderAnalysisHtml', () => {
  it('escapes html and converts the supported markdown subset', () => {
    const html = renderAnalysisHtml('## 总结\n- 第一点 <b>安全</b>\n\n**重要**')
    expect(html).toContain('<div class="ai-h">总结</div>')
    expect(html).toContain('<div class="ai-li">第一点 &lt;b&gt;安全&lt;/b&gt;</div>')
    expect(html).toContain('<div class="ai-gap"></div>')
    expect(html).toContain('<strong>重要</strong>')
  })

  it('returns a placeholder for empty input', () => {
    expect(renderAnalysisHtml('')).toBe('分析结果为空')
  })
})

describe('misc helpers', () => {
  it('escapes html characters', () => {
    expect(escapeHtml(`<a href="x">'&`)).toBe('&lt;a href=&quot;x&quot;&gt;&#39;&amp;')
  })

  it('pretty prints valid json and returns raw text otherwise', () => {
    expect(formatJson('{"a":1}')).toBe('{\n  "a": 1\n}')
    expect(formatJson('broken')).toBe('broken')
    expect(formatJson(null)).toBe('无')
  })

  it('turns empty amount input into null', () => {
    expect(normalizeAmountInput('')).toBeNull()
    expect(normalizeAmountInput('12.5')).toBe('12.5')
  })

  it('formats dates and falls back for invalid values', () => {
    expect(formatDate(null)).toBe('-')
    expect(formatDate('not-a-date')).toBe('not-a-date')
  })
})
