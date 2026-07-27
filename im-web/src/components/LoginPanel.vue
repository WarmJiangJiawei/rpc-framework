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

        <!-- Remember Me Checkbox -->
        <div v-if="isLoginMode" class="form-group remember-me-container">
          <label class="remember-me-label">
            <input type="checkbox" v-model="rememberMe" :disabled="loading" class="hidden-checkbox">
            <span class="custom-checkbox-box"></span>
            <span class="remember-me-text">{{ t('remember_me_label') }}</span>
          </label>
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
        <button class="btn-submit" @click="handleSubmit" :disabled="loading">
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
    const rememberMe = ref(true);

    const loading = imClient.loading;
    const errorMessage = imClient.errorMessage;

    const avatarOptions = ['🐱', '🐶', '🦊', '🦁', '🐼', '🐨', '🐰', '🐯'];

    const toggleMode = (loginMode) => {
      isLoginMode.value = loginMode;
      errorMessage.value = '';
    };

    const handleSubmit = () => {
      // 提交时直接读取 DOM 元素中被填充的值，确保 100% 绕过事件同步滞后限制
      const userEl = document.getElementById('userIdInput');
      const passEl = document.getElementById('passwordInput');
      const uid = userEl ? userEl.value.trim() : userId.value.trim();
      const pwd = passEl ? passEl.value.trim() : password.value.trim();

      if (!uid || !pwd) {
        toast.error('请输入账号ID和密码');
        return;
      }

      // 将最新拉取的值同步回 Vue 状态以便展示
      userId.value = uid;
      password.value = pwd;

      if (isLoginMode.value) {
        imClient.connect(uid, pwd, rememberMe.value);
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

    const syncAutofill = () => {
      const userEl = document.getElementById('userIdInput');
      const passEl = document.getElementById('passwordInput');
      if (userEl && userEl.value && userId.value !== userEl.value) {
        userId.value = userEl.value;
      }
      if (passEl && passEl.value && password.value !== passEl.value) {
        password.value = passEl.value;
      }
    };

    let timer1, timer2, timer3;

    onMounted(() => {
      imClient.registerListener(imListener);
      
      // 多次延迟检测，因为不同浏览器在页面加载后触发填充的时机不同
      timer1 = setTimeout(syncAutofill, 100);
      timer2 = setTimeout(syncAutofill, 300);
      timer3 = setTimeout(syncAutofill, 600);

      document.addEventListener('change', syncAutofill);
      window.addEventListener('focus', syncAutofill);
    });

    onUnmounted(() => {
      imClient.unregisterListener(imListener);
      clearTimeout(timer1);
      clearTimeout(timer2);
      clearTimeout(timer3);
      document.removeEventListener('change', syncAutofill);
      window.removeEventListener('focus', syncAutofill);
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
      rememberMe,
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
  background: var(--bg-login-card);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
  border: 1px solid var(--border-login-card);
  border-radius: 20px;
  padding: 36px;
  width: 100%;
  max-width: 400px;
  box-shadow: var(--shadow-login-card);
  text-align: center;
}

.lang-bar {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  font-size: 11px;
  color: var(--text-login-secondary);
  gap: 6px;
  margin-top: -16px;
  margin-bottom: 12px;
  line-height: 1;
}

.lang-bar span {
  cursor: pointer;
  transition: color 0.2s;
  display: inline-flex;
  align-items: center;
}

.lang-bar span:hover, .lang-bar span.active {
  color: #818cf8;
  font-weight: 600;
}

.lang-bar .divider {
  cursor: default;
  color: var(--border-login-card);
  display: inline-flex;
  align-items: center;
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
  border-bottom: 2px solid var(--border-login-card);
  margin-bottom: 24px;
}

.mode-toggle button {
  flex: 1;
  background: none;
  border: none;
  padding: 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-login-secondary);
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
  color: var(--text-login-secondary);
  margin-bottom: 6px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.form-group input:not([type="checkbox"]) {
  width: 100%;
  background: var(--bg-login-input);
  border: 1px solid var(--border-login-input);
  border-radius: 8px;
  padding: 10px 14px;
  font-size: 13px;
  color: var(--text-login-primary);
  outline: none;
  transition: all 0.2s ease;
}

.form-group input:not([type="checkbox"]):focus {
  border-color: #818cf8;
  box-shadow: 0 0 10px rgba(99, 102, 241, 0.25);
}

.form-group input:not([type="checkbox"]):disabled {
  background: var(--bg-btn-disabled);
  border-color: var(--border-btn-disabled);
  color: var(--text-btn-disabled);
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
  border: 1px solid var(--border-login-avatar);
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
  background: var(--bg-login-avatar);
}

.avatar-item:hover {
  background: var(--bg-login-avatar-hover);
  transform: scale(1.05);
}

.avatar-item.active {
  border-color: #818cf8;
  background: var(--bg-login-avatar-active);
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
  background: var(--bg-btn-disabled);
  border: 1px solid var(--border-btn-disabled);
  color: var(--text-btn-disabled);
  box-shadow: none;
  cursor: not-allowed;
}

.error-msg {
  color: #f43f5e;
  margin-top: 12px;
  font-size: 12px;
  text-align: center;
}

/* Remember Me Checkbox Custom Design */
.remember-me-container {
  margin-top: -6px;
  margin-bottom: 20px;
}

.remember-me-label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  user-select: none;
}

.hidden-checkbox {
  position: absolute;
  opacity: 0;
  width: 0;
  height: 0;
  pointer-events: none;
}

.custom-checkbox-box {
  width: 16px;
  height: 16px;
  border: 1.5px solid var(--border-login-input);
  border-radius: 4px;
  outline: none;
  background: var(--bg-login-input);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: all 0.2s ease;
  cursor: pointer;
  box-sizing: border-box;
  flex-shrink: 0;
}

.hidden-checkbox:checked + .custom-checkbox-box {
  background: #6366f1;
  border-color: #6366f1;
}

.hidden-checkbox:checked + .custom-checkbox-box::after {
  content: "✓";
  color: #ffffff;
  font-size: 10px;
  font-weight: 700;
  line-height: 1;
}

.remember-me-text {
  font-size: 12px;
  color: var(--text-login-secondary);
  font-weight: 500;
}
</style>
