<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { BarChart3, Calendar, Home, LogOut, Menu, UserCog } from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const sidebarOpen = ref(false)

const navItems = [
  { path: '/', label: '总览', icon: Home, key: 'dashboard' },
  { path: '/monthly', label: '月度报告', icon: Calendar, key: 'monthly' },
  { path: '/report', label: '年度报告', icon: BarChart3, key: 'report' },
  { path: '/account', label: '账号设置', icon: UserCog, key: 'account' }
]

const username = computed(() => auth.profile?.username || '')
const initial = computed(() => (username.value ? username.value.charAt(0).toUpperCase() : ''))
const crumb = computed(() => (typeof route.meta.title === 'string' ? route.meta.title : ''))

watch(
  () => route.path,
  () => {
    sidebarOpen.value = false
  }
)

async function onLogout() {
  await auth.logout()
  router.replace('/login')
}
</script>

<template>
  <div class="shell">
    <aside class="sidebar" :class="{ open: sidebarOpen }">
      <div class="sb-brand">
        <span class="logo">AB</span>
        <div>
          <div class="sb-brand-name">AutoBookkeeper</div>
          <div class="sb-brand-sub">个人自动账本</div>
        </div>
      </div>
      <nav class="sb-nav">
        <router-link
          v-for="item in navItems"
          :key="item.key"
          :to="item.path"
          class="nav-item"
          active-class="nav-on"
          :data-nav="item.key"
        >
          <component :is="item.icon" :size="15" :stroke-width="1.75" aria-hidden="true" />{{ item.label }}
        </router-link>
      </nav>
      <div class="sb-foot">
        <div class="sb-user">
          <div class="avatar">
            <img v-if="auth.profile?.avatarData" :src="auth.profile.avatarData" alt="" />
            <span v-else>{{ initial }}</span>
          </div>
          <div style="min-width: 0">
            <div class="sb-user-name">{{ username }}</div>
            <div class="sb-status"><i></i>{{ auth.isDemo ? '演示 · 只读' : '在线' }}</div>
          </div>
        </div>
        <button type="button" class="sb-logout" @click="onLogout">
          <LogOut :size="15" :stroke-width="1.75" aria-hidden="true" />退出登录
        </button>
      </div>
    </aside>
    <div v-if="sidebarOpen" id="sidebarOverlay" class="overlay" @click="sidebarOpen = false"></div>
    <div class="shell-main">
      <header class="topbar">
        <div class="topbar-left">
          <button type="button" class="menu-btn" aria-label="打开菜单" @click="sidebarOpen = !sidebarOpen">
            <Menu :size="16" :stroke-width="1.75" aria-hidden="true" />
          </button>
          <span class="crumb">{{ crumb }}</span>
        </div>
        <div class="topbar-user">
          <span v-if="auth.isDemo" class="badge badge--review">演示账号 · 只读</span>
          <span class="name">{{ username }}</span>
          <div class="avatar">
            <img v-if="auth.profile?.avatarData" :src="auth.profile.avatarData" alt="" />
            <span v-else>{{ initial }}</span>
          </div>
        </div>
      </header>
      <main class="content">
        <slot />
      </main>
    </div>
  </div>
</template>
