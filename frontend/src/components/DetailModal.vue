<script setup lang="ts">
import { onBeforeUnmount, onMounted } from 'vue'
import { formatJson } from '@/utils/format'

const props = defineProps<{ open: boolean; rawText?: string | null; structuredJson?: string | null }>()
const emit = defineEmits<{ (e: 'close'): void }>()

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && props.open) emit('close')
}
onMounted(() => document.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => document.removeEventListener('keydown', onKeydown))
</script>

<template>
  <div
    v-if="open"
    class="modal flex"
    role="dialog"
    aria-modal="true"
    aria-label="AI 识别详情"
    @mousedown.self="emit('close')"
  >
    <div class="modal-card">
      <div class="modal-head">
        <h2>AI 识别详情</h2>
        <span class="modal-hint">原始返回</span>
      </div>
      <div class="modal-body">
        <section>
          <p class="det-label">原始文本</p>
          <pre class="code-block">{{ rawText || '无' }}</pre>
        </section>
        <section>
          <p class="det-label">结构化 JSON</p>
          <pre class="code-block">{{ formatJson(structuredJson) }}</pre>
        </section>
      </div>
      <div class="modal-foot">
        <button type="button" class="btn btn--ghost" @click="emit('close')">关闭</button>
      </div>
    </div>
  </div>
</template>
