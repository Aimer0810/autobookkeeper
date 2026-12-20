<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { ChartConfiguration } from 'chart.js'
import { api } from '@/api/client'
import type { YearlyCategory, YearlyReport } from '@/api/types'
import { INCOME_COLORS, REPORT_COLORS } from '@/utils/chartDefaults'
import ChartCanvas from '@/components/ChartCanvas.vue'
import StatValue from '@/components/StatValue.vue'

const nowYear = new Date().getFullYear()
const yearOptions = [nowYear, nowYear - 1, nowYear - 2]
const year = ref(String(nowYear))
const report = ref<YearlyReport | null>(null)
const loading = ref(true)

async function loadReport() {
  loading.value = true
  try {
    report.value = await api<YearlyReport>(`/api/transactions/yearly-report?year=${year.value}`)
  } catch {
    report.value = null
  } finally {
    loading.value = false
  }
}

onMounted(loadReport)
watch(year, loadReport)

const barConfig = computed<ChartConfiguration | null>(() => {
  if (!report.value) return null
  const labels = report.value.months.map((m) => m.month.slice(5))
  const inc = report.value.months.map((m) => parseFloat(String(m.income)) || 0)
  const exp = report.value.months.map((m) => parseFloat(String(m.expense)) || 0)
  return {
    type: 'bar',
    data: {
      labels,
      datasets: [
        {
          label: '收入',
          data: inc,
          backgroundColor: '#1B7A4C',
          borderRadius: 3,
          barPercentage: 0.55,
          categoryPercentage: 0.68
        },
        {
          label: '支出',
          data: exp,
          backgroundColor: '#1E1E1B',
          borderRadius: 3,
          barPercentage: 0.55,
          categoryPercentage: 0.68
        }
      ]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      interaction: { intersect: false, mode: 'index' },
      plugins: {
        legend: { position: 'top', align: 'end', labels: { boxWidth: 8, boxHeight: 8, padding: 14 } },
        tooltip: { callbacks: { label: (ctx: any) => `${ctx.dataset.label}: ¥${ctx.parsed.y.toFixed(2)}` } }
      },
      scales: {
        x: { grid: { display: false }, border: { display: false } },
        y: { grid: { color: '#ECEBE5' }, border: { display: false }, ticks: { callback: (v: any) => '¥' + v } }
      }
    }
  }
})

function doughnutConfig(
  categories: YearlyCategory[] | undefined,
  palette: string[]
): ChartConfiguration<'doughnut'> | null {
  if (!categories || !categories.length) return null
  return {
    type: 'doughnut',
    data: {
      labels: categories.map((c) => c.category),
      datasets: [
        {
          data: categories.map((c) => parseFloat(String(c.amount)) || 0),
          backgroundColor: palette.slice(0, categories.length),
          borderWidth: 2,
          borderColor: '#fff',
          hoverOffset: 5
        }
      ]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      cutout: '64%',
      plugins: {
        legend: { display: false },
        tooltip: { callbacks: { label: (ctx: any) => `${ctx.label}: ¥${ctx.parsed.toFixed(2)}` } }
      }
    }
  }
}

const incomeConfig = computed(() => doughnutConfig(report.value?.incomeByCategory, INCOME_COLORS))
const expenseConfig = computed(() => doughnutConfig(report.value?.expenseByCategory, REPORT_COLORS))

function detailRows(categories: YearlyCategory[] | undefined, total: string | number) {
  const totalNum = parseFloat(String(total)) || 0
  return (categories || []).map((c) => {
    const pct = totalNum === 0 ? 0 : ((parseFloat(String(c.amount)) || 0) / totalNum) * 100
    return { ...c, pct }
  })
}

const incomeRows = computed(() => detailRows(report.value?.incomeByCategory, report.value?.totalIncome ?? 0))
const expenseRows = computed(() => detailRows(report.value?.expenseByCategory, report.value?.totalExpense ?? 0))
</script>

<template>
  <div class="page-content">
    <div class="page-head">
      <div>
        <h1>年度报告</h1>
        <p>全年收支、分类与结余</p>
      </div>
      <select v-model="year" class="input input--auto" aria-label="选择年份">
        <option v-for="y in yearOptions" :key="y" :value="String(y)">{{ y }} 年</option>
      </select>
    </div>

    <div v-if="loading" class="stats stats--5" aria-hidden="true">
      <div v-for="i in 5" :key="i" class="stat">
        <span class="sk sk-line" :style="{ width: '36px', animationDelay: i * 0.08 + 's' }"></span>
        <span class="sk sk-val" :style="{ animationDelay: i * 0.08 + 's' }"></span>
      </div>
    </div>
    <div v-else-if="report" class="stats stats--5">
      <div class="stat">
        <div class="stat-label">总收入</div>
        <StatValue :value="report.totalIncome" kind="pos" />
      </div>
      <div class="stat">
        <div class="stat-label">总支出</div>
        <StatValue :value="report.totalExpense" kind="neg" />
      </div>
      <div class="stat">
        <div class="stat-label">结余</div>
        <StatValue :value="report.balance" kind="money" />
      </div>
      <div class="stat">
        <div class="stat-label">笔数</div>
        <StatValue :value="report.transactionCount" kind="int" />
      </div>
      <div class="stat">
        <div class="stat-label">月均支出</div>
        <StatValue :value="report.avgMonthlyExpense" kind="money" />
      </div>
    </div>

    <div class="report-grid">
      <section class="card card-pad">
        <div class="card-head">
          <h3 class="card-title">月度收支</h3>
        </div>
        <div class="chart-box chart-box--bar">
          <ChartCanvas v-if="barConfig" :config="barConfig" />
        </div>
      </section>
      <div class="duo-grid">
        <section class="card card-pad">
          <div class="card-head">
            <h3 class="card-title">收入分类</h3>
          </div>
          <div class="chart-box chart-box--sm">
            <ChartCanvas v-if="incomeConfig" :config="incomeConfig" />
          </div>
        </section>
        <section class="card card-pad">
          <div class="card-head">
            <h3 class="card-title">支出分类</h3>
          </div>
          <div class="chart-box chart-box--sm">
            <ChartCanvas v-if="expenseConfig" :config="expenseConfig" />
          </div>
        </section>
      </div>
    </div>

    <div class="duo-grid">
      <section class="card card-pad">
        <div class="card-head">
          <h3 class="card-title">收入明细</h3>
        </div>
        <div class="cat-list">
          <template v-if="incomeRows.length">
            <div v-for="c in incomeRows" :key="c.category" class="cat-item">
              <div class="cat-row">
                <span class="cat-name">{{ c.category }}</span>
                <span class="cat-amt num">¥{{ c.amount }}</span>
              </div>
              <div class="bar"><i class="bar--pos" :style="{ width: Math.min(c.pct, 100) + '%' }"></i></div>
              <div class="cat-sub">
                <span>{{ c.count }} 笔</span><span>{{ c.pct.toFixed(1) }}%</span>
              </div>
            </div>
          </template>
          <p v-else class="muted">暂无数据</p>
        </div>
      </section>
      <section class="card card-pad">
        <div class="card-head">
          <h3 class="card-title">支出明细</h3>
        </div>
        <div class="cat-list">
          <template v-if="expenseRows.length">
            <div v-for="c in expenseRows" :key="c.category" class="cat-item">
              <div class="cat-row">
                <span class="cat-name">{{ c.category }}</span>
                <span class="cat-amt num">¥{{ c.amount }}</span>
              </div>
              <div class="bar"><i class="bar--ink" :style="{ width: Math.min(c.pct, 100) + '%' }"></i></div>
              <div class="cat-sub">
                <span>{{ c.count }} 笔</span><span>{{ c.pct.toFixed(1) }}%</span>
              </div>
            </div>
          </template>
          <p v-else class="muted">暂无数据</p>
        </div>
      </section>
    </div>
  </div>
</template>
