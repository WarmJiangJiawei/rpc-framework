import { ref } from 'vue';

const toasts = ref([]);
let toastId = 0;

export const toast = {
  toasts,
  show(message, type = 'info', duration = 3000) {
    const id = toastId++;
    toasts.value.push({ id, message, type });
    setTimeout(() => {
      toasts.value = toasts.value.filter(t => t.id !== id);
    }, duration);
  },
  success(message, duration) {
    this.show(message, 'success', duration);
  },
  error(message, duration) {
    this.show(message, 'error', duration);
  },
  info(message, duration) {
    this.show(message, 'info', duration);
  }
};
