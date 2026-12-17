import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    permission?: string
    icon?: string
    public?: boolean
    hidden?: boolean
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录', public: true }
  },
  {
    path: '/',
    component: () => import('@/layouts/MainLayout.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/DashboardView.vue'),
        meta: { title: '仪表盘', permission: 'dashboard:read', icon: 'DataBoard' }
      },
      {
        path: 'monitor',
        name: 'monitor',
        component: () => import('@/views/MonitorView.vue'),
        meta: { title: '实时监控', permission: 'monitor:read', icon: 'Monitor' }
      },
      {
        path: 'robots',
        name: 'robots',
        component: () => import('@/views/RobotsView.vue'),
        meta: { title: '机器人', permission: 'robot:read', icon: 'Cpu' }
      },
      {
        path: 'points',
        name: 'points',
        component: () => import('@/views/PointsView.vue'),
        meta: { title: '点位', permission: 'point:read', icon: 'Location' }
      },
      {
        path: 'routes',
        name: 'routes',
        component: () => import('@/views/RoutesView.vue'),
        meta: { title: '路线', permission: 'route:read', icon: 'Guide' }
      },
      {
        path: 'tasks',
        name: 'tasks',
        component: () => import('@/views/TasksView.vue'),
        meta: { title: '任务', permission: 'task:read', icon: 'List' }
      },
      {
        path: 'tasks/:id',
        name: 'task-detail',
        component: () => import('@/views/TaskDetailView.vue'),
        meta: { title: '任务详情', permission: 'task:read', hidden: true }
      },
      {
        path: 'plans',
        name: 'plans',
        component: () => import('@/views/PlansView.vue'),
        meta: { title: '巡检计划', permission: 'task:read', icon: 'Timer' }
      },
      {
        path: 'results',
        name: 'results',
        component: () => import('@/views/ResultsView.vue'),
        meta: { title: '巡检结果', permission: 'result:read', icon: 'Document' }
      },
      {
        path: 'alarms',
        name: 'alarms',
        component: () => import('@/views/AlarmsView.vue'),
        meta: { title: '告警中心', permission: 'alarm:read', icon: 'Bell' }
      },
      {
        path: 'alarm-rules',
        name: 'alarm-rules',
        component: () => import('@/views/AlarmRulesView.vue'),
        meta: { title: '告警规则', permission: 'alarm:read', icon: 'Warning' }
      },
      {
        path: 'users',
        name: 'users',
        component: () => import('@/views/UsersView.vue'),
        meta: { title: '用户管理', permission: 'user:manage', icon: 'User' }
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/dashboard' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  document.title = to.meta.title ? `${to.meta.title} - Robot Inspection Platform` : 'Robot Inspection Platform'

  if (to.meta.public) {
    if (auth.isLoggedIn && to.path === '/login') {
      return '/dashboard'
    }
    return true
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!auth.user) {
    try {
      await auth.fetchMe()
    } catch {
      auth.logout()
      return { path: '/login' }
    }
  }
  const required = to.meta.permission
  if (required && !auth.hasPermission(required)) {
    ElMessage.warning('无权限访问该页面')
    return '/dashboard'
  }
  return true
})

export default router
