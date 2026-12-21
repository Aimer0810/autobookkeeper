<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Camera, KeyRound } from 'lucide-vue-next'
import { ApiError } from '@/api/client'
import { useAuthStore } from '@/stores/auth'
import { formatDate } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()

const profile = computed(() => auth.profile)
const initial = computed(() => (profile.value?.username ? profile.value.username.charAt(0).toUpperCase() : ''))
const avatarNotice = ref('')
const avatarError = ref(false)
let avatarTimer: number | undefined

function showAvatarNotice(message: string, isError = false) {
  avatarNotice.value = message
  avatarError.value = isError
  window.clearTimeout(avatarTimer)
  avatarTimer = window.setTimeout(() => (avatarNotice.value = ''), 2500)
}

async function onAvatarChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  if (file.size > 2 * 1024 * 1024) {
    showAvatarNotice('图片不能超过 2MB', true)
    input.value = ''
    return
  }
  const reader = new FileReader()
  reader.onload = async () => {
    const base64 = String(reader.result || '')
    try {
      await auth.uploadAvatar(base64)
      showAvatarNotice('头像已更新')
    } catch (e) {
      showAvatarNotice(e instanceof ApiError ? e.message : '上传失败', true)
    }
  }
  reader.readAsDataURL(file)
  input.value = ''
}

const rotating = ref(false)
async function rotateToken() {
  if (rotating.value || !window.confirm('重置后旧 Token 立即失效，iPhone 快捷指令需要换成新 Token。确认重置？')) return
  rotating.value = true
  try {
    await auth.rotateToken()
    showAvatarNotice('Token 已重置，请更新快捷指令中的请求头')
  } catch (e) {
    showAvatarNotice(e instanceof ApiError ? e.message : '重置失败', true)
  } finally {
    rotating.value = false
  }
}

const curPw = ref('')
const newPw = ref('')
const cfmPw = ref('')
const pwError = ref('')
const pwOk = ref('')
const savingPw = ref(false)

async function changePassword() {
  pwError.value = ''
  pwOk.value = ''
  if (!curPw.value || !newPw.value) {
    pwError.value = '请填写密码'
    return
  }
  if (newPw.value.length < 6) {
    pwError.value = '至少 6 位'
    return
  }
  if (newPw.value !== cfmPw.value) {
    pwError.value = '两次不一致'
    return
  }
  savingPw.value = true
  try {
    await auth.changePassword(curPw.value, newPw.value)
    curPw.value = ''
    newPw.value = ''
    cfmPw.value = ''
    pwOk.value = '密码已修改，请重新登录'
    await router.replace({ path: '/login', query: { notice: '密码已修改，请重新登录' } })
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) pwError.value = '当前密码错误'
    else pwError.value = '修改失败'
  } finally {
    savingPw.value = false
  }
}
</script>

<template>
  <div class="page-content">
    <div class="page-head">
      <div>
        <h1>账号设置</h1>
        <p>资料、头像与登录密码</p>
      </div>
    </div>

    <section v-if="profile" class="card card-pad profile-card">
      <div class="profile-top">
        <div class="profile-ava-wrap">
          <div class="profile-ava">
            <img v-if="profile.avatarData" :src="profile.avatarData" alt="" />
            <span v-else>{{ initial }}</span>
          </div>
          <label v-if="!auth.isDemo" class="profile-ava-edit" title="更换头像">
            <Camera :size="14" :stroke-width="1.75" aria-hidden="true" />
            <input type="file" accept="image/*" @change="onAvatarChange" />
          </label>
        </div>
        <div>
          <div class="profile-name">{{ profile.username || '-' }}</div>
          <div class="profile-hint">点击头像可更换，不超过 2MB</div>
        </div>
      </div>
      <div v-if="auth.isDemo" class="notice">演示账号为只读模式：可浏览全部页面与报表，不能修改账目、资料或密码。</div>
      <div v-if="avatarNotice" class="notice" :class="avatarError ? 'notice--error' : 'notice--ok'">
        {{ avatarNotice }}
      </div>
      <div class="kv">
        <div class="kv-row">
          <span>用户名</span>
          <div class="kv-val">{{ profile.username || '-' }}</div>
        </div>
        <div class="kv-row">
          <span>Owner Key</span>
          <div class="kv-val mono">{{ profile.ownerKey || '-' }}</div>
        </div>
        <div class="kv-row">
          <span>API Token</span>
          <div class="kv-val mono kv-trunc">{{ profile.apiToken || '-' }}</div>
        </div>
        <div v-if="!auth.isDemo" class="kv-row">
          <span>设备凭证</span>
          <div class="kv-val">
            <button type="button" class="btn btn--ghost btn--sm" :disabled="rotating" @click="rotateToken">
              <KeyRound :size="14" :stroke-width="1.75" aria-hidden="true" />重置 Token
            </button>
          </div>
        </div>
        <div class="kv-row">
          <span>注册时间</span>
          <div class="kv-val">{{ formatDate(profile.createdAt) }}</div>
        </div>
      </div>
    </section>

    <section v-if="!auth.isDemo" class="card card-pad pwd-card">
      <div class="card-head">
        <div>
          <h2 class="card-title">修改密码</h2>
          <p class="card-sub">修改成功后所有设备上的网页登录会失效，需要重新登录</p>
        </div>
      </div>
      <div v-if="pwError" class="notice notice--error">{{ pwError }}</div>
      <div v-if="pwOk" class="notice notice--ok">{{ pwOk }}</div>
      <form class="form-stack form-stack--narrow" @submit.prevent="changePassword">
        <div class="field">
          <label for="curPw">当前密码</label>
          <input id="curPw" v-model="curPw" type="password" class="input" placeholder="输入当前密码" />
        </div>
        <div class="field">
          <label for="newPw">新密码</label>
          <input id="newPw" v-model="newPw" type="password" class="input" placeholder="至少 6 位" />
        </div>
        <div class="field">
          <label for="cfmPw">确认新密码</label>
          <input id="cfmPw" v-model="cfmPw" type="password" class="input" placeholder="再次输入新密码" />
        </div>
        <div>
          <button type="submit" class="btn btn--primary" :disabled="savingPw">保存密码</button>
        </div>
      </form>
    </section>
  </div>
</template>
