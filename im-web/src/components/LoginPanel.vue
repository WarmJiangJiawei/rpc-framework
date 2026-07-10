<template>
  <div class="login-wrapper">
    <div class="login-card">
      <!-- Language Bar -->
      <div class="lang-bar">
        <span :class="{ active: locale === 'zh' }" @click="setLocale('zh')">简中</span>
        <span class="divider">|</span>
        <span :class="{ active: locale === 'en' }" @click="setLocale('en')">EN</span>
      </div>

      <div class="logo">
        <span class="logo-icon">💬</span>
        <h1>{{ t('logo_title') }}</h1>
        <p class="subtitle">{{ t('logo_subtitle') }}</p>
      </div>

      <!-- Mode Selector -->
      <div class="mode-toggle">
        <button :class="{ active: isLoginMode }" @click="toggleMode(true)">{{ t('login_tab') }}</button>
        <button :class="{ active: !isLoginMode }" @click="toggleMode(false)">{{ t('register_tab') }}</button>
      </div>

      <!-- Form Body -->
      <div class="form-body">
        <div class="form-group">
          <label for="userIdInput">{{ t('input_user_id') }}</label>
          <input 
            id="userIdInput" 
            type="text" 
            v-model="userId" 
            :placeholder="t('placeholder_user_id')" 
            :disabled="loading"
          >
        </div>

        <div v-if="!isLoginMode" class="form-group">
          <label for="usernameInput">{{ t('input_username') }}</label>
          <input 
            id="usernameInput" 
            type="text" 
            v-model="username" 
            :placeholder="t('placeholder_username')" 
            :disabled="loading"
          >
        </div>

        <div class="form-group">
          <label for="passwordInput">{{ t('input_password') }}</label>
          <input 
            id="passwordInput" 
            type="password" 
            v-model="password" 
            :placeholder="t('placeholder_password')" 
            @keyup.enter="handleSubmit"
            :disabled="loading"
          >
        </div>

        <!-- Avatar Picker (Only for Register) -->
        <div v-if="!isLoginMode" class="form-group">
          <label>{{ t('input_avatar') }}</label>
          <div class="avatar-grid">
            <span 
              v-for="item in avatarOptions" 
              :key="item" 
              class="avatar-item"
              :class="{ active: selectedAvatar === item }"
              @click="selectedAvatar = item"
            >
              {{ item }}
            </span>
          </div>
        </div>

        <!-- Submit Button -->
        <button class="btn-submit" @click="handleSubmit" :disabled="loading || !userId.trim() || !password.trim()">
          <span v-if="loading">{{ t('btn_waiting') }}</span>
          <span v-else>{{ isLoginMode ? t('btn_login') : t('btn_register') }}</span>
        </button>

        <div v-if="errorMessage" class="error-msg">{{ errorMessage }}</div>
      </div>
    </div>
  </div>
</template>

<script>
import { ref, onMounted, onUnmounted } from 'vue';
import imClient from '../services/imClient';
import { i18n } from '../services/i18n';
import { toast } from '../services/toast';

export default {
  name: 'LoginPanel',
  setup() {
    const isLoginMode = ref(true);
    const userId = ref('');
    const username = ref('');
    const password = ref('');
    const selectedAvatar = ref('🐱');

    const loading = imClient.loading;
    const errorMessage = imClient.errorMessage;

    const avatarOptions = ['🐱', '🐶', '🦊', '🦁', '🐼', '🐨', '🐰', '🐯'];

    const toggleMode = (loginMode) => {
      isLoginMode.value = loginMode;
      errorMessage.value = '';
    };

    const handleSubmit = () => {
      const uid = userId.value.trim();
      const pwd = password.value.trim();
      if (!uid || !pwd) return;

      if (isLoginMode.value) {
        imClient.connect(uid, pwd);
      } else {
        const name = username.value.trim() || uid;
        imClient.register(uid, name, pwd, selectedAvatar.value);
      }
    };

    const imListener = {
      register(packet) {
        if (packet.success) {
          toast.success(i18n.t('alert_register_success'));
          isLoginMode.value = true;
          password.value = '';
        } else {
          toast.error(i18n.t('alert_register_fail') + ': ' + packet.message);
        }
      }
    };

    onMounted(() => {
      imClient.registerListener(imListener);
    });

    onUnmounted(() => {
      imClient.unregisterListener(imListener);
    });

    return {
      t: i18n.t,
      locale: i18n.locale,
      setLocale: i18n.setLocale,
      isLoginMode,
      userId,
      username,
      password,
      selectedAvatar,
      loading,
      errorMessage,
      avatarOptions,
      toggleMode,
      handleSubmit
    };
  }
};
</script>

<style scoped>
.login-wrapper {
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100vh;
  width: 100vw;
  background: var(--bg-app-wrapper);
}

.login-card {
  background: rgba(30, 41, 59, 0.7);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 20px;
  padding: 36px;
  width: 100%;
  max-width: 400px;
  box-shadow: 0 25px 50px -12px rgba(0, 0, 0, 0.5);
  text-align: center;
}

.lang-bar {
  display: flex;
  justify-content: flex-end;
  font-size: 11px;
  color: var(--text-sidebar-secondary);
  gap: 6px;
  margin-top: -16px;
  margin-bottom: 12px;
}

.lang-bar span {
  cursor: pointer;
  transition: color 0.2s;
}

.lang-bar span:hover, .lang-bar span.active {
  color: #818cf8;
  font-weight: 600;
}

.lang-bar .divider {
  cursor: default;
  color: rgba(255, 255, 255, 0.15);
}

.logo {
  margin-bottom: 24px;
}

.logo-icon {
  font-size: 44px;
  display: inline-block;
  margin-bottom: 6px;
  filter: drop-shadow(0 0 10px rgba(99, 102, 241, 0.3));
}

.logo h1 {
  font-size: 22px;
  font-weight: 700;
  color: var(--text-sidebar-primary);
  margin-bottom: 4px;
}

.logo .subtitle {
  font-size: 12px;
  color: var(--text-sidebar-secondary);
}

/* Mode toggles */
.mode-toggle {
  display: flex;
  border-bottom: 2px solid rgba(255, 255, 255, 0.06);
  margin-bottom: 24px;
}

.mode-toggle button {
  flex: 1;
  background: none;
  border: none;
  padding: 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-sidebar-secondary);
  cursor: pointer;
  transition: all 0.2s;
}

.mode-toggle button.active {
  color: #818cf8;
  border-bottom: 2px solid #818cf8;
  margin-bottom: -2px;
}

.form-body {
  text-align: left;
}

.form-group {
  margin-bottom: 18px;
}

.form-group label {
  display: block;
  font-size: 11px;
  font-weight: 600;
  color: var(--text-sidebar-secondary);
  margin-bottom: 6px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.form-group input {
  width: 100%;
  background: rgba(15, 23, 42, 0.4);
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 8px;
  padding: 10px 14px;
  font-size: 13px;
  color: var(--text-sidebar-primary);
  outline: none;
  transition: all 0.2s ease;
}

.form-group input:focus {
  border-color: #818cf8;
  box-shadow: 0 0 10px rgba(99, 102, 241, 0.25);
}

.form-group input:disabled {
  background: rgba(255, 255, 255, 0.05);
  color: #64748b;
  cursor: not-allowed;
}

/* Avatar Grid */
.avatar-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-top: 8px;
}

.avatar-item {
  font-size: 22px;
  padding: 6px;
  text-align: center;
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
  background: rgba(15, 23, 42, 0.4);
}

.avatar-item:hover {
  background: rgba(255, 255, 255, 0.08);
  transform: scale(1.05);
}

.avatar-item.active {
  border-color: #818cf8;
  background: rgba(99, 102, 241, 0.2);
  box-shadow: 0 0 8px rgba(99, 102, 241, 0.3);
}

.btn-submit {
  width: 100%;
  background: linear-gradient(135deg, #6366f1 0%, #4f46e5 100%);
  border: none;
  border-radius: 8px;
  color: #ffffff;
  padding: 11px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.25s ease;
  margin-top: 12px;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.35);
}

.btn-submit:hover:not(:disabled) {
  background: linear-gradient(135deg, #818cf8 0%, #6366f1 100%);
  box-shadow: 0 4px 16px rgba(99, 102, 241, 0.5);
}

.btn-submit:disabled {
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid rgba(255, 255, 255, 0.04);
  color: rgba(255, 255, 255, 0.2);
  box-shadow: none;
  cursor: not-allowed;
}

.error-msg {
  color: #f43f5e;
  margin-top: 12px;
  font-size: 12px;
  text-align: center;
}
</style>
