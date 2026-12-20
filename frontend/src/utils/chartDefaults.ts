import { Chart } from 'chart.js/auto'

Chart.defaults.font.family = "'Segoe UI', -apple-system, 'PingFang SC', 'Microsoft YaHei', sans-serif"
Chart.defaults.font.size = 11
Chart.defaults.color = '#77776F'
Chart.defaults.borderColor = '#ECEBE5'
Chart.defaults.plugins.tooltip.backgroundColor = '#161614'
Chart.defaults.plugins.tooltip.titleFont = { size: 11, weight: 600 }
Chart.defaults.plugins.tooltip.bodyFont = { size: 11 }
Chart.defaults.plugins.tooltip.padding = 10
Chart.defaults.plugins.tooltip.cornerRadius = 6
Chart.defaults.plugins.tooltip.boxWidth = 8
Chart.defaults.plugins.tooltip.boxHeight = 8
Chart.defaults.animation = Object.assign({}, Chart.defaults.animation, { duration: 420, easing: 'easeOutQuart' })

export const REPORT_COLORS = [
  '#2B54D8',
  '#1B7A4C',
  '#94753E',
  '#161614',
  '#6C8DF2',
  '#5A9C74',
  '#B59358',
  '#8A8A82',
  '#2145B8',
  '#8FC0A2'
]

export const INCOME_COLORS = [
  '#1B7A4C',
  '#2B54D8',
  '#94753E',
  '#161614',
  '#5A9C74',
  '#6C8DF2',
  '#B59358',
  '#8A8A82',
  '#8FA893',
  '#2449BE'
]

export const CHART_COLORS = {
  income: '#1B7A4C',
  expense: '#1E1E1B',
  incomeFill: 'rgba(27,122,76,.08)',
  expenseFill: 'rgba(30,30,27,.05)'
}

export { Chart }
