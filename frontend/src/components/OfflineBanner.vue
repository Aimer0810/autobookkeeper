<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'

const online = ref(typeof navigator === 'undefined' ? true : navigator.onLine)

function update() {
  online.value = navigator.onLine
  if (online.value) {
    window.dispatchEvent(new CustomEvent('ab-online'))
  }
}

onMounted(() => {
  window.addEventListener('online', update)
  window.addEventListener('offline', update)
})
onBeforeUnmount(() => {
  window.removeEventListener('online', update)
  window.removeEventListener('offline', update)
})
</script>

<template>
  <div
    v-if="!online"
    class="notice notice--error"
    role="status"
    style="margin: 0; border-radius: 0; text-align: center"
  >
    当前处于离线状态，账目可能不是最新，操作将在恢复网络后可用。
  </div>
</template>
