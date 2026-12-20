<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { api, ApiError } from '@/api/client'
import type { Transaction } from '@/api/types'
import { categoriesFor, type TxType } from '@/utils/categories'

const props = defineProps<{ open: boolean; transaction: Transaction | null }>()
const emit = defineEmits<{ (e: 'close'): void; (e: 'saved'): void }>()

const form = reactive({
  date: '',
  amount: '' as string | number,
  merchant: '',
  type: '支出' as TxType,
  category: '其他',
  status: 'NEEDS_REVIEW'
})
const saving = ref(false)
const error = ref('')

const categoryOptions = computed(() => categoriesFor(form.type, form.category))

watch(
  () => [props.open, props.transaction] as const,
  ([open, tx]) => {
    if (!open || !tx) return
    error.value = ''
    form.date = tx.transactionDate || ''
    form.amount = tx.amount ?? ''
    form.merchant = tx.merchant || ''
    form.type = tx.type === '收入' ? '收入' : '支出'
    form.category = tx.category || '其他'
    form.status = tx.status || 'NEEDS_REVIEW'
  },
  { immediate: true }
)

watch(
  () => form.type,
  (type) => {
    const options = categoriesFor(type)
    if (!options.includes(form.category)) form.category = options[0]
  }
)

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && props.open) emit('close')
}
onMounted(() => document.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => document.removeEventListener('keydown', onKeydown))

async function save() {
  if (!props.transaction || saving.value) return
  saving.value = true
  error.value = ''
  try {
    await api(`/api/transactions/${props.transaction.id}`, {
      method: 'PATCH',
      body: {
        transactionDate: form.date || null,
        amount: form.amount === '' ? null : form.amount,
        merchant: form.merchant || null,
        type: form.type,
        category: form.category,
        status: form.status
      }
    })
    emit('saved')
    emit('close')
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : '保存失败'
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div
    v-if="open"
    class="modal flex"
    role="dialog"
    aria-modal="true"
    aria-label="编辑账目"
    @mousedown.self="emit('close')"
  >
    <div class="modal-card">
      <div class="modal-head">
        <h2>编辑账目</h2>
        <span class="modal-hint">修改后立即生效</span>
      </div>
      <div class="modal-body modal-grid">
        <div v-if="error" class="notice notice--error" style="grid-column: 1 / -1">{{ error }}</div>
        <div class="field">
          <label for="eDate">日期</label>
          <input id="eDate" v-model="form.date" type="date" class="input" />
        </div>
        <div class="field">
          <label for="eAmt">金额</label>
          <input id="eAmt" v-model="form.amount" type="number" step="0.01" min="0" class="input" />
        </div>
        <div class="field">
          <label for="eMerch">商户</label>
          <input id="eMerch" v-model="form.merchant" type="text" class="input" />
        </div>
        <div class="field">
          <label for="eType">类型</label>
          <select id="eType" v-model="form.type" class="input">
            <option value="支出">支出</option>
            <option value="收入">收入</option>
          </select>
        </div>
        <div class="field">
          <label for="eCat">分类</label>
          <select id="eCat" v-model="form.category" class="input">
            <option v-for="c in categoryOptions" :key="c" :value="c">{{ c }}</option>
          </select>
        </div>
        <div class="field">
          <label for="eStat">状态</label>
          <select id="eStat" v-model="form.status" class="input">
            <option value="PROCESSED">已处理</option>
            <option value="NEEDS_REVIEW">需复核</option>
            <option value="FAILED">失败</option>
          </select>
        </div>
      </div>
      <div class="modal-foot">
        <button type="button" class="btn btn--ghost" @click="emit('close')">取消</button>
        <button type="button" class="btn btn--primary" :disabled="saving" @click="save">
          {{ saving ? '保存中…' : '保存' }}
        </button>
      </div>
    </div>
  </div>
</template>
