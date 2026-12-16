<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../../stores/auth'

const router = useRouter()
const authStore = useAuthStore()

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  nickname: '',
  phone: '',
  email: '',
})
const loading = ref(false)

async function handleRegister() {
  const username = form.username.trim()
  if (username.length < 3 || username.length > 50) {
    ElMessage.warning('用户名长度需在 3~50 之间')
    return
  }
  if (form.password.length < 6 || form.password.length > 64) {
    ElMessage.warning('密码长度需在 6~64 之间')
    return
  }
  if (form.password !== form.confirmPassword) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  loading.value = true
  try {
    await authStore.register({
      username,
      password: form.password,
      nickname: form.nickname.trim() || undefined,
      phone: form.phone.trim() || undefined,
      email: form.email.trim() || undefined,
    })
    await authStore.login({ username, password: form.password })
    ElMessage.success('注册成功，已自动登录')
    router.replace('/portal')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '注册失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <el-card class="auth-card" shadow="never">
      <div class="auth-header">
        <div class="auth-logo">ECops</div>
        <h2 class="auth-title">注册新账号</h2>
        <p class="auth-subtitle">新用户默认角色为 USER，注册后进入商城前台</p>
      </div>
      <el-form label-position="top" @submit.prevent="handleRegister">
        <el-form-item label="用户名" required>
          <el-input
            v-model="form.username"
            size="large"
            placeholder="3~50 位用户名"
            maxlength="50"
            autocomplete="username"
          />
        </el-form-item>
        <el-form-item label="密码" required>
          <el-input
            v-model="form.password"
            size="large"
            type="password"
            show-password
            placeholder="6~64 位密码"
            maxlength="64"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-form-item label="确认密码" required>
          <el-input
            v-model="form.confirmPassword"
            size="large"
            type="password"
            show-password
            placeholder="请再次输入密码"
            maxlength="64"
            autocomplete="new-password"
            @keyup.enter="handleRegister"
          />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" size="large" maxlength="50" placeholder="选填" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" size="large" maxlength="20" placeholder="选填" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" size="large" maxlength="100" placeholder="选填" />
        </el-form-item>
        <el-button
          type="primary"
          size="large"
          class="auth-submit"
          :loading="loading"
          @click="handleRegister"
        >
          注册并登录
        </el-button>
      </el-form>
      <div class="auth-links">
        <router-link to="/login">已有账号？去登录</router-link>
        <router-link to="/portal">返回商城</router-link>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.auth-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100vh;
  padding: 20px 16px;
  box-sizing: border-box;
  background: linear-gradient(160deg, #fff4ec 0%, #f5f7fa 65%);
}

.auth-card {
  width: 100%;
  max-width: 460px;
}

.auth-header {
  margin-bottom: 20px;
  text-align: center;
}

.auth-logo {
  display: inline-block;
  margin-bottom: 8px;
  padding: 4px 12px;
  border-radius: 16px;
  background: #ff5000;
  color: #fff;
  font-size: 14px;
  font-weight: 700;
  letter-spacing: 1px;
}

.auth-title {
  margin: 0 0 6px;
  font-size: 22px;
  color: #303133;
}

.auth-subtitle {
  margin: 0;
  font-size: 12px;
  line-height: 1.5;
  color: #909399;
}

.auth-submit {
  width: 100%;
  margin-top: 4px;
}

.auth-links {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 16px;
  font-size: 13px;
}

.auth-links a {
  color: #ff5000;
  text-decoration: none;
}
</style>
