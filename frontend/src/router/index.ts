import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/LoginView.vue'),
      meta: { public: true, title: '登录' }
    },
    {
      path: '/',
      name: 'dashboard',
      component: () => import('@/views/DashboardView.vue'),
      meta: { title: '总览' }
    },
    {
      path: '/monthly',
      name: 'monthly',
      component: () => import('@/views/MonthlyView.vue'),
      meta: { title: '月度报告' }
    },
    {
      path: '/report',
      name: 'report',
      component: () => import('@/views/ReportView.vue'),
      meta: { title: '年度报告' }
    },
    {
      path: '/account',
      name: 'account',
      component: () => import('@/views/AccountView.vue'),
      meta: { title: '账号设置' }
    },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ]
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (to.meta.public) {
    // Do not block the first paint of /login on the session probe; if a valid
    // session exists we redirect as soon as the probe resolves.
    if (!auth.booted) {
      void auth.fetchProfile().then(() => {
        if (auth.loggedIn) router.replace('/')
      })
    } else if (auth.loggedIn) {
      return { path: '/' }
    }
    return true
  }
  if (!auth.booted) await auth.fetchProfile()
  if (!auth.loggedIn) {
    return { path: '/login' }
  }
  return true
})

router.afterEach((to) => {
  const title = typeof to.meta.title === 'string' ? to.meta.title : ''
  document.title = title ? `${title} · AutoBookkeeper` : 'AutoBookkeeper · 个人自动账本'
})

export default router
