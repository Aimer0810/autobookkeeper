export const CATEGORIES: Record<'支出' | '收入', string[]> = {
  支出: ['餐饮', '交通', '购物', '住房', '医疗', '娱乐', '生活缴费', '转账', '其他', '未分类'],
  收入: ['工资', '奖金', '报销', '退款', '转账收入', '其他收入']
}

export type TxType = keyof typeof CATEGORIES

export function isTxType(value: string | null | undefined): value is TxType {
  return value === '支出' || value === '收入'
}

export function categoriesFor(type: string, selected?: string | null): string[] {
  const base = isTxType(type) ? [...CATEGORIES[type]] : [...CATEGORIES['支出'], ...CATEGORIES['收入']]
  if (selected && !base.includes(selected)) base.push(selected)
  return base
}

/** Current month in yyyy-MM format. */
export function currentMonth(now = new Date()): string {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`
}
