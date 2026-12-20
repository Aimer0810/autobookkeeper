import { describe, expect, it } from 'vitest'
import { categoriesFor, currentMonth, isTxType } from '@/utils/categories'

describe('categories', () => {
  it('returns expense and income lists by type', () => {
    expect(categoriesFor('支出')).toContain('餐饮')
    expect(categoriesFor('收入')).toEqual(['工资', '奖金', '报销', '退款', '转账收入', '其他收入'])
  })

  it('returns both lists when type is empty', () => {
    const all = categoriesFor('')
    expect(all).toContain('餐饮')
    expect(all).toContain('工资')
  })

  it('keeps a selected category that is not in the default list', () => {
    expect(categoriesFor('支出', '自定义分类')).toContain('自定义分类')
  })

  it('validates transaction type labels', () => {
    expect(isTxType('支出')).toBe(true)
    expect(isTxType('收入')).toBe(true)
    expect(isTxType('EXPENSE')).toBe(false)
  })
})

describe('currentMonth', () => {
  it('formats yyyy-MM with padding', () => {
    expect(currentMonth(new Date(2026, 0, 5))).toBe('2026-01')
    expect(currentMonth(new Date(2026, 11, 20))).toBe('2026-12')
  })
})
