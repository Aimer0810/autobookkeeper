<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { ChartConfiguration } from 'chart.js'
import { Sparkles } from 'lucide-vue-next'
import { api, ApiError } from '@/api/client'
import type { MonthlySummary, PageResult, Transaction } from '@/api/types'
import { currentMonth } from '@/utils/categories'
import { renderAnalysisHtml } from '@/utils/format'
import { REPORT_COLORS } from '@/utils/chartDefaults'
import ChartCanvas from '@/components/ChartCanvas.vue'
import StatValue from '@/components/StatValue.vue'

const month = ref(currentMonth())
const summary = ref<MonthlySummary | null>(null)
const summaryLoading = ref(true)
const txs = ref<Transaction[]>([])
const merchantsLoading = ref(true)

const catConfig = computed<ChartConfiguration | null>(() => {
  const cats = summary.value?.expenseCategorySummaries || []
  if (!cats.length) return null
  return {
    type: 'doughnut',
    data: {
      labels: cats.map((c) => c.category),
      datasets: [
        {
          data: cats.map((c) => parseFloat(String(c.amount)) || 0),
          backgroundColor: REPORT_COLORS.slice(0, cats.length),
          borderWidth: 2,
          borderColor: '#fff',
          hoverOffset: 5
        }
      ]
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      cutout: '62%',
      plugins: {
        legend: { position: 'bottom', labels: { boxWidth: 8, boxHeight: 8, padding: 12, font: { size: 11 } } },
        tooltip: { callbacks: { label: (ctx: any) => `${ctx.label}: ¥${ctx.parsed.toFixed(2)}` } }
      }
    }
  }
})

const topMerchants = computed(() => {
  const map: Record<string, { count: number; total: number }> = {}
  txs.value
    .filter((t) => t.type === '支出')
    .forEach((t) => {
      if (!map[t.merchant]) map[t.merchant] = { count: 0, total: 0 }
      map[t.merchant].count++
      map[t.merchant].total += parseFloat(String(t.amount)) || 0
    })
  const top = Object.entries(map)
    .sort((a, b) => b[1].total - a[1].total)
    .slice(0, 5)
  const max = top.length ? top[0][1].total : 1
  return top.map(([name, data]) => ({ name, ...data, pct: (data.total / max) * 100 }))
})

async function loadSummary() {
  summaryLoading.value = true
  try {
    summary.value = await api<MonthlySummary>(`/api/transactions/summary?month=${month.value}`)
  } catch {
    summary.value = null
  } finally {
    summaryLoading.value = false
  }
}

async function loadMerchants() {
  merchantsLoading.value = true
  try {
    const page = await api<PageResult<Transaction>>(`/api/transactions?month=${month.value}&page=0&size=200`)
    txs.value = page.content || []
  } catch {
    txs.value = []
  } finally {
    merchantsLoading.value = false
  }
}

function loadAll() {
  aiHtml.value = ''
  aiStarted.value = false
  return Promise.all([loadSummary(), loadMerchants()])
}

onMounted(loadAll)
watch(month, loadAll)

const aiLoading = ref(false)
const aiStarted = ref(false)
const aiError = ref('')
const aiHtml = ref('')

async function runAnalysis() {
  if (aiLoading.value) return
  aiLoading.value = true
  aiStarted.value = true
  aiError.value = ''
  aiHtml.value = ''
  try {
    const data = await api<{ month: string; analysis: string }>(`/api/transactions/ai-analysis?month=${month.value}`)
    aiHtml.value = renderAnalysisHtml(data.analysis || '')
  } catch (e) {
    aiError.value = e instanceof ApiError ? e.message : '分析失败，请稍后重试。'
  } finally {
    aiLoading.value = false
  }
}
</script>

<template>
  <div class="page-content">
    <div class="page-head">
      <div>
        <h1>月度报告</h1>
        <p>当月收支、分类与高频商户</p>
      </div>
      <input v-model="month" type="month" class="input input--auto" aria-label="选择月份" />
    </div>

    <div v-if="summaryLoading" class="stats" aria-hidden="true">
      <div class="stat"><span class="sk sk-line" style="width: 36px"></span><span class="sk sk-val"></span></div>
      <div class="stat">
        <span class="sk sk-line" style="width: 36px; animation-delay: 0.12s"></span>
        <span class="sk sk-val" style="animation-delay: 0.12s"></span>
      </div>
      <div class="stat">
        <span class="sk sk-line" style="width: 36px; animation-delay: 0.24s"></span>
        <span class="sk sk-val" style="animation-delay: 0.24s"></span>
      </div>
    </div>
    <div v-else-if="summary" class="stats">
      <div class="stat">
        <div class="stat-label">收入</div>
        <StatValue :value="summary.incomeTotal" kind="pos" />
      </div>
      <div class="stat">
        <div class="stat-label">支出</div>
        <StatValue :value="summary.expenseTotal" kind="neg" />
      </div>
      <div class="stat">
        <div class="stat-label">结余</div>
        <StatValue :value="summary.balance" kind="money" />
      </div>
    </div>

    <div class="split-grid">
      <section class="card card-pad">
        <div class="card-head">
          <h3 class="card-title">支出分类</h3>
        </div>
        <div class="chart-box chart-box--tall">
          <ChartCanvas v-if="catConfig" :config="catConfig" />
        </div>
      </section>
      <section class="card card-pad">
        <div class="card-head">
          <h3 class="card-title">高频商户 TOP 5</h3>
        </div>
        <div class="rank-list">
          <p v-if="merchantsLoading" class="muted">加载中…</p>
          <template v-else-if="topMerchants.length">
            <div v-for="(m, i) in topMerchants" :key="m.name" class="rank">
              <div class="rank-row">
                <span class="rank-idx mono">{{ String(i + 1).padStart(2, '0') }}</span>
                <span class="rank-name">{{ m.name }}</span>
                <span class="rank-amt num">¥{{ m.total.toFixed(2) }}</span>
              </div>
              <div class="rank-bar"><i :style="{ width: m.pct + '%' }"></i></div>
              <div class="rank-sub">{{ m.count }} 笔</div>
            </div>
          </template>
          <p v-else class="muted">本月无支出记录</p>
        </div>
      </section>
    </div>

    <section class="card">
      <div class="card-head card-head--pad">
        <div class="ai-head">
          <span class="ai-tag">AI</span>
          <div>
            <h3 class="card-title">智能分析</h3>
            <p class="card-sub">基于当月账目生成消费总结</p>
          </div>
        </div>
        <button type="button" class="btn btn--primary btn--sm" :disabled="aiLoading" @click="runAnalysis">
          <Sparkles :size="14" :stroke-width="1.75" aria-hidden="true" />
          {{ aiLoading ? '分析中…' : '生成分析' }}
        </button>
      </div>
      <div class="card-body">
        <div v-if="aiLoading" class="ai-loading">
          <span class="spinner spinner--sm"></span><span>正在分析当月消费数据…</span>
        </div>
        <div v-else-if="aiError" class="muted">{{ aiError }}</div>
        <!-- eslint-disable-next-line vue/no-v-html -->
        <div v-else-if="aiStarted && aiHtml" class="ai-body" v-html="aiHtml"></div>
        <p v-else class="ai-empty-note">点击「生成分析」，让模型总结当月的消费结构与变化。</p>
      </div>
    </section>
  </div>
</template>
