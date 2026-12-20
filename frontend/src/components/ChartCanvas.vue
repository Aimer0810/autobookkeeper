<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { ChartConfiguration } from 'chart.js'
import { Chart } from '@/utils/chartDefaults'

const props = defineProps<{ config: ChartConfiguration | null }>()
const canvas = ref<HTMLCanvasElement | null>(null)
let chart: Chart | null = null

function render() {
  if (chart) {
    chart.destroy()
    chart = null
  }
  if (canvas.value && props.config) {
    chart = new Chart(canvas.value, props.config)
  }
}

onMounted(render)
watch(() => props.config, render)
onBeforeUnmount(() => {
  if (chart) {
    chart.destroy()
    chart = null
  }
})
</script>

<template>
  <canvas ref="canvas"></canvas>
</template>
