<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppShell from '@/components/AppShell.vue'
import OfflineBanner from '@/components/OfflineBanner.vue'

const route = useRoute()
const isPublic = computed(() => Boolean(route.meta.public))
</script>

<template>
  <OfflineBanner />
  <router-view v-if="isPublic" />
  <AppShell v-else>
    <router-view />
  </AppShell>
</template>
