<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { formatStat, type StatKind } from '@/utils/format'

const props = withDefaults(defineProps<{ value: number | string; kind?: StatKind }>(), { kind: 'money' })

const reducedMotion = typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
const display = ref(formatStat(props.value, props.kind))
let raf = 0

function run(to: number) {
  cancelAnimationFrame(raf)
  if (reducedMotion || !to) {
    display.value = formatStat(to, props.kind)
    return
  }
  const duration = 520
  const start = performance.now()
  const tick = (now: number) => {
    const progress = Math.min(1, (now - start) / duration)
    const eased = 1 - Math.pow(1 - progress, 3)
    display.value = formatStat(to * eased, props.kind)
    if (progress < 1) raf = requestAnimationFrame(tick)
  }
  raf = requestAnimationFrame(tick)
}

onMounted(() => run(Number(props.value) || 0))
watch(
  () => Number(props.value) || 0,
  (value) => run(value)
)
onBeforeUnmount(() => cancelAnimationFrame(raf))

const cls = computed(() => ['stat-value', 'num', props.kind === 'pos' ? 'stat-value--pos' : ''])
</script>

<template>
  <div :class="cls">{{ display }}</div>
</template>
