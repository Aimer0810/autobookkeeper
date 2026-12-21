<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '@/api/client'
import { useAuthStore } from '@/stores/auth'
import type { DemoStatus } from '@/api/types'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const mode = ref<'login' | 'register'>('login')
const username = ref('')
const password = ref('')
const inviteCode = ref('')
const submitting = ref(false)
const notice = ref(typeof route.query.notice === 'string' ? route.query.notice : '')
const noticeIsError = ref(false)
const demoEnabled = ref(false)
const demoLoading = ref(false)

onMounted(async () => {
  try {
    const status = await fetch('/api/auth/demo-status').then((r) => (r.ok ? (r.json() as Promise<DemoStatus>) : null))
    demoEnabled.value = Boolean(status?.enabled)
  } catch {
    demoEnabled.value = false
  }
})

async function enterDemo() {
  if (demoLoading.value) return
  notice.value = ''
  noticeIsError.value = false
  demoLoading.value = true
  try {
    await auth.demoLogin()
    await router.replace('/')
  } catch (error) {
    noticeIsError.value = true
    notice.value = error instanceof ApiError && error.status === 404 ? '演示账号未启用' : '演示账号暂时不可用'
  } finally {
    demoLoading.value = false
  }
}

const title = computed(() => (mode.value === 'login' ? '登录' : '注册账号'))
const sub = computed(() => (mode.value === 'login' ? '使用账号继续' : '填写信息，创建你的账本'))

function switchMode(next: 'login' | 'register') {
  mode.value = next
  notice.value = ''
  noticeIsError.value = false
}

function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 400) return '用户名至少3位，密码至少6位'
    if (error.status === 401) return '用户名或密码错误'
    if (error.status === 403) return '邀请码错误'
    if (error.status === 409) return '用户名已存在'
    if (error.status === 429) return '操作过于频繁，请稍后再试'
    return error.message
  }
  return '操作失败'
}

async function submit() {
  if (submitting.value) return
  notice.value = ''
  noticeIsError.value = false
  submitting.value = true
  try {
    if (mode.value === 'login') {
      await auth.login(username.value, password.value)
    } else {
      await auth.register(username.value, password.value, inviteCode.value)
    }
    await router.replace('/')
  } catch (error) {
    noticeIsError.value = true
    notice.value = errorMessage(error)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="auth">
    <section class="auth-art">
      <div class="brand brand--light"><span class="logo">AB</span><span>AutoBookkeeper</span></div>
      <div class="auth-hero">
        <p class="eyebrow">Personal Ledger · 个人自动账本</p>
        <h1>截图。<br /><span class="dim">入账。</span></h1>
        <p class="lede">把支付截图交给 AI，自动读出金额、商户、日期与分类，记进你自己的账本。</p>
        <ol class="feature-list">
          <li>
            <span class="idx">01</span>
            <div><b>识别</b><span class="d">多模态模型读取截图中的交易信息</span></div>
          </li>
          <li>
            <span class="idx">02</span>
            <div><b>入账</b><span class="d">iPhone 轻点背面，快捷指令自动上传</span></div>
          </li>
          <li>
            <span class="idx">03</span>
            <div><b>复盘</b><span class="d">月度、年度报表与分类统计</span></div>
          </li>
        </ol>
      </div>
      <p class="auth-foot">© 2026 AutoBookkeeper</p>
    </section>
    <section class="auth-panel">
      <div class="auth-card">
        <div class="brand auth-mobile-brand"><span class="logo">AB</span><span>AutoBookkeeper</span></div>
        <h2>{{ title }}</h2>
        <p class="auth-sub">{{ sub }}</p>
        <div v-if="notice" class="notice" :class="noticeIsError ? 'notice--error' : 'notice--ok'">{{ notice }}</div>
        <form v-if="mode === 'login'" class="form-stack" @submit.prevent="submit">
          <div class="field">
            <label for="loginUsername">用户名</label>
            <input
              id="loginUsername"
              v-model="username"
              type="text"
              autocomplete="username"
              minlength="3"
              class="input"
              placeholder="输入用户名"
            />
          </div>
          <div class="field">
            <label for="loginPassword">密码</label>
            <input
              id="loginPassword"
              v-model="password"
              type="password"
              autocomplete="current-password"
              minlength="6"
              class="input"
              placeholder="输入密码"
            />
          </div>
          <button type="submit" class="btn btn--primary btn--full" :disabled="submitting">登录</button>
          <p class="auth-switch">
            还没有账号？<button type="button" class="link" @click="switchMode('register')">注册</button>
          </p>
        </form>
        <div v-if="demoEnabled && mode === 'login'" class="auth-demo">
          <span class="auth-demo-sep">或</span>
          <button type="button" class="btn btn--ghost btn--full" :disabled="demoLoading" @click="enterDemo">
            {{ demoLoading ? '进入中…' : '体验演示账号（只读）' }}
          </button>
          <p class="auth-demo-hint">预置 12 个月模拟账目，可直接查看看板与报表，不会改动任何数据</p>
        </div>
        <form v-else class="form-stack" @submit.prevent="submit">
          <div class="field">
            <label for="regUser">用户名</label>
            <input
              id="regUser"
              v-model="username"
              type="text"
              autocomplete="username"
              minlength="3"
              class="input"
              placeholder="至少 3 位"
            />
          </div>
          <div class="field">
            <label for="regPass">密码</label>
            <input
              id="regPass"
              v-model="password"
              type="password"
              autocomplete="new-password"
              minlength="6"
              class="input"
              placeholder="至少 6 位"
            />
          </div>
          <div class="field">
            <label for="regCode">邀请码</label>
            <input id="regCode" v-model="inviteCode" type="password" class="input" placeholder="输入邀请码" />
          </div>
          <button type="submit" class="btn btn--primary btn--full" :disabled="submitting">注册</button>
          <p class="auth-switch">
            已有账号？<button type="button" class="link" @click="switchMode('login')">登录</button>
          </p>
        </form>
      </div>
    </section>
  </div>
</template>
