<template>
  <div class="login-wrapper">
    <div class="login-card">
      <div class="login-header">
        <div class="logo-text">GINGER IM</div>
        <h2>运营管理控制台</h2>
        <p class="subtitle">企业级消息系统运维与数据审计中心</p>
      </div>

      <el-form :model="loginForm" class="login-form" size="large" @keyup.enter="submitLogin">
        <el-form-item>
          <el-input 
            v-model="loginForm.username" 
            placeholder="管理员账号" 
          />
        </el-form-item>
        <el-form-item>
          <el-input 
            v-model="loginForm.password" 
            type="password" 
            placeholder="管理员密码" 
            show-password
          />
        </el-form-item>
        <el-button 
          type="primary" 
          class="btn-login" 
          :loading="loading" 
          @click="submitLogin"
        >
          登录控制台
        </el-button>
      </el-form>

      <div class="login-footer">
        <span>Ginger IM Enterprise Management System</span>
        <span>v2.0.0</span>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import api from '../services/adminApi';

const router = useRouter();
const loading = ref(false);

const loginForm = reactive({
  username: 'admin',
  password: 'admin123'
});

const submitLogin = async () => {
  if (!loginForm.username || !loginForm.password) {
    ElMessage.warning('请输入管理员账号与密码');
    return;
  }
  loading.value = true;
  try {
    const res = await api.post('/api/admin/auth/login', {
      username: loginForm.username,
      password: loginForm.password
    });
    loading.value = false;
    if (res.data.success) {
      localStorage.setItem('admin_token', res.data.token);
      localStorage.setItem('admin_username', res.data.username);
      localStorage.setItem('admin_nickname', res.data.nickname);
      localStorage.setItem('admin_role', res.data.role);
      ElMessage.success('登录成功');
      router.push('/dashboard');
    } else {
      ElMessage.error(res.data.message || '登录失败');
    }
  } catch (err) {
    loading.value = false;
    ElMessage.error('无法连接后台服务，请确保后台正常运行！');
  }
};
</script>

<style scoped>
.login-wrapper {
  height: 100vh;
  display: flex;
  justify-content: center;
  align-items: center;
  background: #f1f5f9;
}

.login-card {
  width: 400px;
  padding: 40px;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  box-shadow: 0 10px 25px rgba(0, 0, 0, 0.05);
}

.login-header {
  text-align: center;
  margin-bottom: 30px;
}

.logo-text {
  font-size: 24px;
  font-weight: 800;
  color: #0f172a;
  letter-spacing: 1px;
  margin-bottom: 8px;
}

.login-header h2 {
  margin: 0;
  font-size: 20px;
  color: #1e293b;
  font-weight: 600;
}

.subtitle {
  color: #64748b;
  font-size: 13px;
  margin-top: 6px;
}

.btn-login {
  width: 100%;
  margin-top: 10px;
  font-weight: 600;
  background-color: #2563eb;
}

.login-footer {
  margin-top: 28px;
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #94a3b8;
}
</style>
