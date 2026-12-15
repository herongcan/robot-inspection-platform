<template>
  <div class="login-page">
    <div class="brand-panel">
      <div class="brand-badge">RIP</div>
      <h1>Robot Inspection Platform</h1>
      <p class="brand-subtitle">智能巡检机器人管理平台</p>
      <ul class="brand-points">
        <li>HTTP + MQTT 双协议设备接入与独立设备 SDK</li>
        <li>任务调度、实时遥测与告警处理闭环</li>
        <li>Redis / RabbitMQ / TDengine / WebSocket</li>
      </ul>
    </div>

    <div class="login-card">
      <h2>登录</h2>
      <p class="muted">使用演示账号体验平台</p>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" size="large" placeholder="请输入用户名" :prefix-icon="User" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            size="large"
            placeholder="请输入密码"
            :prefix-icon="Lock"
          />
        </el-form-item>
        <el-button type="primary" size="large" class="submit-btn" :loading="loading" @click="submit">
          登 录
        </el-button>
      </el-form>

      <div class="demo-accounts">
        <div class="demo-title">演示账号</div>
        <div>管理员：<code>admin</code> / <code>admin123</code></div>
        <div>操作员：<code>operator</code> / <code>operator123</code></div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: 'admin', password: 'admin123' })
const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  loading.value = true
  try {
    await auth.login(form.username.trim(), form.password)
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    router.push(redirect)
  } catch {
    // Error message is shown by the HTTP interceptor.
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 72px;
  padding: 40px;
  background: radial-gradient(circle at 15% 20%, #1f4b8f 0%, #12223f 45%, #0b1220 100%);
}

.brand-panel {
  color: #fff;
  max-width: 460px;
}

.brand-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 54px;
  height: 54px;
  border-radius: 14px;
  background: linear-gradient(135deg, #409eff, #36cfc9);
  font-weight: 700;
  letter-spacing: 1px;
  margin-bottom: 22px;
}

.brand-panel h1 {
  margin: 0 0 10px;
  font-size: 34px;
  letter-spacing: 0.5px;
}

.brand-subtitle {
  margin: 0 0 28px;
  color: #a9c4e8;
  font-size: 17px;
}

.brand-points {
  margin: 0;
  padding-left: 18px;
  color: #c6d7ee;
  line-height: 2;
  font-size: 14px;
}

.login-card {
  width: 400px;
  padding: 34px 36px 28px;
  background: #fff;
  border-radius: 14px;
  box-shadow: 0 24px 60px rgba(0, 0, 0, 0.35);
}

.login-card h2 {
  margin: 0 0 6px;
  font-size: 24px;
}

.login-card .muted {
  margin: 0 0 22px;
}

.submit-btn {
  width: 100%;
  margin-top: 6px;
}

.demo-accounts {
  margin-top: 22px;
  padding: 12px 14px;
  border-radius: 8px;
  background: #f5f7fa;
  color: #606266;
  font-size: 12px;
  line-height: 1.9;
}

.demo-title {
  font-weight: 600;
  color: #303133;
}

.demo-accounts code {
  background: #e9eef7;
  border-radius: 4px;
  padding: 1px 5px;
  color: #2f5aa8;
}

@media (max-width: 900px) {
  .brand-panel {
    display: none;
  }

  .login-page {
    padding: 20px;
  }

  .login-card {
    width: 100%;
    max-width: 400px;
  }
}
</style>
