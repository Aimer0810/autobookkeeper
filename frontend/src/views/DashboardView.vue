<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import type { ChartConfiguration } from 'chart.js'
import {
  CheckCheck,
  Copy,
  Database,
  Download,
  Eye,
  EyeOff,
  FileUp,
  KeyRound,
  Search,
  SearchX,
  Inbox,
  Upload
} from 'lucide-vue-next'
import { api, ApiError, downloadBlob } from '@/api/client'
import type { ImportResult, MonthlySummary, PageResult, Transaction, TrendResponse } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import { categoriesFor, currentMonth } from '@/utils/categories'
import { CHART_COLORS, REPORT_COLORS } from '@/utils/chartDefaults'
import ChartCanvas from '@/components/ChartCanvas.vue'
import StatValue from '@/components/StatValue.vue'
import EditTransactionModal from '@/components/EditTransactionModal.vue'
import DetailModal from '@/components/DetailModal.vue'

const auth = useAuthStore()

const month = ref(currentMonth())
const summary = ref<MonthlySummary | null>(null)
const sumLoading = ref(true)
const txs = ref<Transaction[]>([])
const txLoading = ref(true)
const trend = ref<TrendResponse['months']>([])

const filters = reactive({
  merchant: '',
  id: '',
  type: '',
  category: '',
  reviewOnly: false
})
const filterCategories = computed(() => {
  const list = categoriesFor(filters.type || '', filters.category || undefined)
  return filters.category ? list : categoriesFor(filters.type || '')
})

const dashNotice = ref('')
let noticeTimer: number | undefined
function showNotice(message: string) {
  dashNotice.value = message
  window.clearTimeout(noticeTimer)
  noticeTimer = window.setTimeout(() => (dashNotice.value = ''), 3000)
}

const freshIds = ref<Set<string>>(new Set())
let maxSeenId: number | null = null
let txEnterKey = ''
const stagger = ref(false)
const listKey = ref(0)
const hlId = ref('')

const filteredRows = computed(() => {
  const mq = filters.merchant.trim().toLowerCase()
  const iq = filters.id.trim()
  return txs.value.filter((tx) => {
    if (filters.reviewOnly && tx.status !== 'NEEDS_REVIEW') return false
    if (filters.type && tx.type !== filters.type) return false
    if (filters.category && tx.category !== filters.category) return false
    if (iq && String(tx.id) !== iq) return false
    if (
      mq &&
      !String(tx.merchant || '')
        .toLowerCase()
        .includes(mq)
    )
      return false
    return true
  })
})

watch(
  () => filters.type,
  () => {
    filters.category = ''
  }
)

const trendConfig = computed<ChartConfiguration | null>(() => {
  if (!trend.value.length) return null
  const labels = trend.value.map((m) => m.month.slice(2))
  const income = trend.value.map((m) => parseFloat(String(m.income)) || 0)
  const expense = trend.value.map((m) => parseFloat(String(m.expense)) || 0)
  return {
    type: 'line',
    data: {
      labels,
      datasets: [
        {
          label: '收入',
          data: income,
          borderColor: CHART_COLORS.income,
          backgroundColor: CHART_COLORS.incomeFill,
          fill: true,
          tension: 0.3,
          pointRadius: 3,
          pointHoverRadius: 5,
          borderWidth: 2
        },
        {
          label: '支出',
          data: expense,
          borderColor: CHART_COLORS.expense,
          backgroundColor: CHART_COLORS.expenseFill,
          fill: true,
          tension: 0.3,
          pointRadius: 3,
          pointHoverRadius: 5,
          borderWidth: 2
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

async function loadSummary() {
  sumLoading.value = true
  try {
    summary.value = await api<MonthlySummary>(`/api/transactions/summary?month=${month.value}`)
  } catch (e) {
    summary.value = null
    showNotice(e instanceof ApiError ? e.message : '汇总加载失败')
  } finally {
    sumLoading.value = false
  }
}

async function loadTx() {
  txLoading.value = true
  try {
    const page = await api<PageResult<Transaction>>(`/api/transactions?month=${month.value}&page=0&size=100`)
    const rows = page.content || []
    const maxId = rows.reduce((m, x) => Math.max(m, Number(x.id) || 0), 0)
    const fresh = new Set<string>(
      maxSeenId === null ? [] : rows.filter((x) => Number(x.id) > (maxSeenId as number)).map((x) => String(x.id))
    )
    if (maxId) maxSeenId = maxId
    freshIds.value = fresh
    const monthChanged = month.value !== txEnterKey
    txEnterKey = month.value
    stagger.value = monthChanged || listKey.value === 0
    txs.value = rows
    listKey.value += 1
    if (fresh.size) {
      window.setTimeout(() => {
        const next = new Set(freshIds.value)
        fresh.forEach((id) => next.delete(id))
        freshIds.value = next
      }, 1800)
    }
  } catch (e) {
    showNotice(e instanceof ApiError ? e.message : '账目加载失败')
  } finally {
    txLoading.value = false
  }
}

async function loadTrend() {
  try {
    const data = await api<TrendResponse>('/api/transactions/trend?months=6')
    trend.value = data.months || []
  } catch {
    /* chart is non-critical */
  }
}

async function loadAll() {
  await Promise.all([loadSummary(), loadTx(), loadTrend()])
}

watch(month, () => {
  hlId.value = ''
  loadAll()
})

onMounted(loadAll)

// ---- row actions ----
const activeModal = ref<'edit' | 'detail' | null>(null)
const activeTx = ref<Transaction | null>(null)
const detailData = reactive({ rawText: '', structuredJson: '' })

async function patchTx(tx: Transaction, changes: Record<string, unknown>) {
  return api<Transaction>(`/api/transactions/${tx.id}`, {
    method: 'PATCH',
    body: {
      transactionDate: tx.transactionDate,
      amount: tx.amount,
      merchant: tx.merchant,
      type: tx.type || '支出',
      category: tx.category,
      status: tx.status,
      ...changes
    }
  })
}

async function onQuickCat(tx: Transaction, event: Event) {
  const category = (event.target as HTMLSelectElement).value
  try {
    await patchTx(tx, { category })
    showNotice('已保存')
    await loadAll()
  } catch (e) {
    showNotice(e instanceof ApiError ? e.message : '保存失败')
  }
}

async function markDone(tx: Transaction) {
  try {
    await patchTx(tx, { status: 'PROCESSED' })
    await loadAll()
  } catch (e) {
    showNotice(e instanceof ApiError ? e.message : '操作失败')
  }
}

async function openEdit(tx: Transaction) {
  try {
    const full = await api<Transaction>(`/api/transactions/${tx.id}`)
    activeTx.value = full
    activeModal.value = 'edit'
  } catch (e) {
    showNotice(e instanceof ApiError ? e.message : '加载失败')
  }
}

function closeModal() {
  activeModal.value = null
}

async function onSaved() {
  await loadAll()
}

async function openDetail(tx: Transaction) {
  try {
    const full = await api<Transaction>(`/api/transactions/${tx.id}`)
    detailData.rawText = full.rawText || '无'
    detailData.structuredJson = full.structuredJson || ''
    activeModal.value = 'detail'
  } catch (e) {
    showNotice(e instanceof ApiError ? e.message : '加载失败')
  }
}

async function deleteTx(tx: Transaction) {
  if (!window.confirm('确认删除？')) return
  try {
    await api(`/api/transactions/${tx.id}`, { method: 'DELETE' })
    await loadAll()
  } catch (e) {
    showNotice(e instanceof ApiError ? e.message : '删除失败')
  }
}

// ---- summary helpers ----
function badgeClass(status: string) {
  return status === 'NEEDS_REVIEW' ? 'badge badge--review' : status === 'PROCESSED' ? 'badge badge--ok' : 'badge'
}
function badgeText(status: string) {
  return status === 'NEEDS_REVIEW' ? '需复核' : status === 'PROCESSED' ? '已处理' : status
}

// ---- toolbar tools ----
const tknShown = ref(false)
const tokenText = computed(() => auth.profile?.apiToken || '未获取')

async function copyToken() {
  const token = auth.profile?.apiToken
  if (!token) return
  try {
    await navigator.clipboard.writeText(token)
    showNotice('已复制')
  } catch {
    showNotice('复制失败，请手动选择复制')
  }
}

async function exportCsv() {
  try {
    const response = await api<Response>(`/api/transactions/export?month=${month.value}`, { raw: true })
    const blob = await response.blob()
    downloadBlob(`autobookkeeper-${month.value}.csv`, blob)
  } catch (e) {
    showNotice(e instanceof ApiError ? e.message : '导出失败')
  }
}

const locId = ref('')
async function locateTx() {
  const id = locId.value.trim()
  if (!id) {
    showNotice('请输入交易 ID')
    return
  }
  try {
    const tx = await api<Transaction>(`/api/transactions/${id}`)
    if (tx.transactionDate) month.value = tx.transactionDate.slice(0, 7)
    hlId.value = id
    filters.id = id
    await nextTick()
    await loadAll()
    document.getElementById('txList')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
    showNotice(`已定位 ID ${id}`)
  } catch {
    showNotice('未找到')
  }
}

const legacyToken = ref('')
async function migrateLegacy() {
  try {
    const result = await api<{ migratedCount: number }>('/api/auth/migrate-legacy', {
      method: 'POST',
      body: { legacyToken: legacyToken.value }
    })
    showNotice(`迁移完成：${result.migratedCount} 条`)
    await loadAll()
  } catch (e) {
    showNotice(e instanceof ApiError ? e.message : '迁移失败')
  }
}

const importNotice = ref('')
const importResult = ref('')

async function onImportFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  importNotice.value = ''
  importResult.value = ''
  const form = new FormData()
  form.append('file', file)
  try {
    const data = await api<ImportResult>('/api/transactions/import', { method: 'POST', body: form })
    if (data.status === 'error') {
      importNotice.value = data.message || '导入失败'
    } else {
      importResult.value = `导入成功：${data.imported} 条（共 ${data.total} 条${data.skipped ? `，跳过重复 ${data.skipped} 条` : ''}）`
      await loadAll()
    }
  } catch (e) {
    importNotice.value = '导入失败：' + (e instanceof ApiError ? e.message : '')
  }
  input.value = ''
}
</script>

<template>
  <div class="page-content">
    <div class="page-head">
      <div>
        <h1>概览</h1>
        <p>当月收支与最近账目</p>
      </div>
    </div>

    <div v-if="dashNotice" class="notice">{{ dashNotice }}</div>

    <section class="card card-pad">
      <div class="card-head">
        <div>
          <h2 class="card-title">月份账目</h2>
          <p class="card-sub">{{ month }}</p>
        </div>
        <button type="button" class="btn btn--ghost btn--sm" @click="exportCsv">
          <Download :size="14" :stroke-width="1.75" aria-hidden="true" />导出
        </button>
      </div>
      <div class="filters">
        <div>
          <label class="flabel" for="monthF">月份</label>
          <input id="monthF" v-model="month" type="month" class="input" />
        </div>
        <div>
          <label class="flabel" for="merchF">商户</label>
          <input id="merchF" v-model="filters.merchant" type="search" placeholder="关键字" class="input" />
        </div>
        <div>
          <label class="flabel" for="idF">ID</label>
          <input id="idF" v-model="filters.id" type="search" placeholder="例如 520" class="input" />
        </div>
        <div>
          <label class="flabel" for="typeF">类型</label>
          <select id="typeF" v-model="filters.type" class="input">
            <option value="">全部</option>
            <option value="支出">支出</option>
            <option value="收入">收入</option>
          </select>
        </div>
        <div>
          <label class="flabel" for="catF">分类</label>
          <select id="catF" v-model="filters.category" class="input">
            <option value="">全部</option>
            <option v-for="c in filterCategories" :key="c" :value="c">{{ c }}</option>
          </select>
        </div>
      </div>
      <div class="summary">
        <div v-if="sumLoading" class="stats" aria-hidden="true">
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
        <template v-else-if="summary">
          <div class="stats">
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
          <div class="chips">
            <template v-if="summary.incomeCategorySummaries?.length || summary.expenseCategorySummaries?.length">
              <span v-for="c in summary.incomeCategorySummaries" :key="'in-' + c.category" class="chip chip--in">
                <i class="dot"></i><span>{{ c.category }}</span
                ><b class="num">¥{{ c.amount }}</b>
              </span>
              <span v-for="c in summary.expenseCategorySummaries" :key="'out-' + c.category" class="chip">
                <i class="dot"></i><span>{{ c.category }}</span
                ><b class="num">¥{{ c.amount }}</b>
              </span>
            </template>
            <span v-else class="chips-empty">暂无分类数据</span>
          </div>
        </template>
        <p v-else class="muted">加载失败</p>
      </div>
    </section>

    <section class="card card-pad">
      <div class="card-head">
        <div>
          <h2 class="card-title">最近账目</h2>
          <p class="card-sub">按交易日期倒序 · 悬停可编辑</p>
        </div>
        <label class="check"><input v-model="filters.reviewOnly" type="checkbox" /><span>只看需复核</span></label>
      </div>
      <div id="txList">
        <div v-if="txLoading" class="tx-list" aria-hidden="true">
          <div class="sk-tx">
            <div class="sk-row">
              <span class="sk sk-line" style="width: 42%"></span>
              <span class="sk sk-line" style="width: 64%; height: 9px; animation-delay: 0.1s"></span>
            </div>
            <span class="sk sk-val" style="animation-delay: 0.1s"></span>
          </div>
          <div class="sk-tx">
            <div class="sk-row">
              <span class="sk sk-line" style="width: 36%; animation-delay: 0.08s"></span>
              <span class="sk sk-line" style="width: 58%; height: 9px; animation-delay: 0.18s"></span>
            </div>
            <span class="sk sk-val" style="animation-delay: 0.18s"></span>
          </div>
          <div class="sk-tx">
            <div class="sk-row">
              <span class="sk sk-line" style="width: 48%; animation-delay: 0.16s"></span>
              <span class="sk sk-line" style="width: 66%; height: 9px; animation-delay: 0.26s"></span>
            </div>
            <span class="sk sk-val" style="animation-delay: 0.26s"></span>
          </div>
        </div>
        <div v-else-if="!filteredRows.length" class="empty">
          <component
            :is="
              filters.reviewOnly
                ? CheckCheck
                : filters.merchant || filters.id || filters.type || filters.category
                  ? SearchX
                  : Inbox
            "
            :size="22"
            :stroke-width="1.5"
            aria-hidden="true"
          />
          <b>{{
            filters.reviewOnly
              ? '暂无需复核账目'
              : filters.merchant || filters.id || filters.type || filters.category
                ? '没有匹配的账目'
                : '这个月还没有账目'
          }}</b>
          <span>{{
            filters.reviewOnly
              ? '置信度低的识别结果会出现在这里'
              : filters.merchant || filters.id || filters.type || filters.category
                ? '换个关键字或切换月份试试'
                : '用 iPhone 快捷指令上传支付截图，或导入账单文件'
          }}</span>
        </div>
        <div v-else :key="listKey" class="tx-list" :class="{ 'tx-list--enter': stagger }">
          <div
            v-for="(tx, idx) in filteredRows"
            :key="tx.id"
            class="tx"
            :class="{ 'tx--hl': hlId === String(tx.id), 'tx--new': freshIds.has(String(tx.id)) }"
            :style="stagger ? `--d:${Math.min(idx, 12) * 26}ms` : ''"
          >
            <div class="tx-main">
              <div class="tx-merchant">{{ tx.merchant }}</div>
              <div class="tx-meta">
                <span class="mono">#{{ tx.id }}</span
                ><span>{{ tx.transactionDate || '' }}</span
                ><span>{{ tx.type || '支出' }}</span
                ><span>{{ tx.category }}</span
                ><span :class="badgeClass(tx.status)">{{ badgeText(tx.status) }}</span>
              </div>
            </div>
            <div class="tx-side">
              <div class="tx-amount num" :class="{ pos: tx.type === '收入' }">
                {{ tx.type === '收入' ? '+' : '-' }}¥{{ tx.amount }}
              </div>
              <div class="tx-actions">
                <select v-if="!auth.isDemo" class="mini-select" :value="tx.category" @change="onQuickCat(tx, $event)">
                  <option v-for="c in categoriesFor(tx.type || '支出', tx.category)" :key="c" :value="c">
                    {{ c }}
                  </option>
                </select>
                <button v-if="!auth.isDemo" type="button" class="mini-btn" @click="openEdit(tx)">编辑</button>
                <button type="button" class="mini-btn" @click="openDetail(tx)">详情</button>
                <button
                  v-if="!auth.isDemo && tx.status === 'NEEDS_REVIEW'"
                  type="button"
                  class="mini-btn mini-btn--primary"
                  @click="markDone(tx)"
                >
                  已处理
                </button>
                <button v-if="!auth.isDemo" type="button" class="mini-btn mini-btn--danger" @click="deleteTx(tx)">
                  删除
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <div class="chart-grid">
      <section class="card card-pad">
        <div class="card-head">
          <div>
            <h3 class="card-title">收支趋势</h3>
            <p class="card-sub">近 6 个月</p>
          </div>
        </div>
        <div class="chart-box">
          <ChartCanvas v-if="trendConfig" :config="trendConfig" />
        </div>
      </section>
      <section class="card card-pad">
        <div class="card-head">
          <div>
            <h3 class="card-title">支出分类</h3>
            <p class="card-sub">当月构成</p>
          </div>
        </div>
        <div class="chart-box">
          <ChartCanvas v-if="catConfig" :config="catConfig" />
        </div>
      </section>
    </div>

    <section class="tools">
      <div class="section-label">接入与工具</div>
      <div v-if="!auth.isDemo" class="card card-pad token-card">
        <div class="card-head token-head">
          <div class="tool-head">
            <span class="tool-icon"><KeyRound :size="15" :stroke-width="1.75" aria-hidden="true" /></span>
            <div>
              <div class="tool-title">API Token</div>
              <p class="card-sub">iPhone 快捷指令 · <code>X-API-Token</code> 请求头</p>
            </div>
          </div>
          <div class="btn-row">
            <button type="button" class="btn btn--ghost btn--sm" @click="tknShown = !tknShown">
              <component :is="tknShown ? EyeOff : Eye" :size="14" :stroke-width="1.75" aria-hidden="true" />
              <span>{{ tknShown ? '隐藏' : '显示' }}</span>
            </button>
            <button type="button" class="btn btn--primary btn--sm" @click="copyToken">
              <Copy :size="14" :stroke-width="1.75" aria-hidden="true" />复制
            </button>
          </div>
        </div>
        <code class="token-box" :class="{ 'tk-blur': !tknShown }">{{ tokenText }}</code>
      </div>

      <div class="tool-grid">
        <div class="card card-pad tool-card">
          <div class="tool-head">
            <span class="tool-icon"><Search :size="15" :stroke-width="1.75" aria-hidden="true" /></span>
            <div class="tool-title">快速定位</div>
          </div>
          <p class="tool-desc">输入交易 ID，跳到对应月份</p>
          <div class="inline-form">
            <input v-model="locId" type="search" placeholder="交易 ID" class="input" @keydown.enter="locateTx" />
            <button type="button" class="btn btn--dark" @click="locateTx">定位</button>
          </div>
        </div>
        <div v-if="!auth.isDemo" class="card card-pad tool-card">
          <div class="tool-head">
            <span class="tool-icon"><Database :size="15" :stroke-width="1.75" aria-hidden="true" /></span>
            <div class="tool-title">旧数据迁移</div>
          </div>
          <p class="tool-desc">用旧版 Token 迁移历史账单</p>
          <div class="inline-form">
            <input v-model="legacyToken" type="password" placeholder="旧版 Token" class="input" />
            <button type="button" class="btn btn--dark" @click="migrateLegacy">迁移</button>
          </div>
        </div>
        <div v-if="!auth.isDemo" class="card card-pad tool-card">
          <div class="tool-head">
            <span class="tool-icon"><Upload :size="15" :stroke-width="1.75" aria-hidden="true" /></span>
            <div class="tool-title">导入账单</div>
          </div>
          <p class="tool-desc">支付宝 / 微信 CSV、XLSX</p>
          <div v-if="importNotice" class="notice notice--error">{{ importNotice }}</div>
          <div v-if="importResult" class="notice notice--ok">{{ importResult }}</div>
          <label class="btn btn--ghost btn--block file-btn">
            <FileUp :size="14" :stroke-width="1.75" aria-hidden="true" />选择文件
            <input type="file" accept=".csv,.xlsx,.CSV,.XLSX" @change="onImportFile" />
          </label>
        </div>
      </div>
    </section>
  </div>

  <EditTransactionModal :open="activeModal === 'edit'" :transaction="activeTx" @close="closeModal" @saved="onSaved" />
  <DetailModal
    :open="activeModal === 'detail'"
    :raw-text="detailData.rawText"
    :structured-json="detailData.structuredJson"
    @close="closeModal"
  />
</template>
