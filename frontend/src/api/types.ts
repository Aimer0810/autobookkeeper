export interface Transaction {
  id: number
  transactionDate: string | null
  amount: string | number
  merchant: string
  type: '支出' | '收入' | string
  category: string
  status: 'PROCESSED' | 'NEEDS_REVIEW' | 'FAILED' | string
  confidence?: number
  source?: string
  rawText?: string | null
  structuredJson?: string | null
  createdAt?: string
}

export interface PageResult<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
}

export interface CategorySummary {
  category: string
  amount: string | number
}

export interface MonthlySummary {
  month: string
  incomeTotal: number | string
  expenseTotal: number | string
  balance: number | string
  incomeCategorySummaries: CategorySummary[]
  expenseCategorySummaries: CategorySummary[]
}

export interface TrendPoint {
  month: string
  income: number | string
  expense: number | string
}

export interface TrendResponse {
  months: TrendPoint[]
}

export interface YearlyCategory {
  category: string
  amount: string | number
  count: number
}

export interface YearlyReport {
  year: number
  totalIncome: string | number
  totalExpense: string | number
  balance: string | number
  months: TrendPoint[]
  incomeByCategory: YearlyCategory[]
  expenseByCategory: YearlyCategory[]
  transactionCount: number
  avgMonthlyExpense: string | number
}

export interface Profile {
  username: string
  ownerKey: string
  apiToken: string
  avatarData: string | null
  createdAt: string
  demo: boolean
}

export interface DemoStatus {
  enabled: boolean
}

export interface ImportResult {
  status: 'ok' | 'error'
  imported?: number
  skipped?: number
  total?: number
  message?: string
}

export interface AuthResponse {
  username: string
  token: string
}
