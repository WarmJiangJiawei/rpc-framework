import axios from 'axios';
import CryptoJS from 'crypto-js';
import JSEncrypt from 'jsencrypt';

const BASE_URL = 'http://localhost:8080';

// 创建通用的 Axios 客户端实例
const api = axios.create({
  baseURL: BASE_URL,
  timeout: 5000,
});

// 会话密钥存储对象（保存在内存中，防止页面刷新残留泄漏）
let sessionId = null;
let aesKey = null; // CryptoJS WordArray
let aesIv = null;  // CryptoJS WordArray

// 用来合并/排队高并发请求时的握手 Promise，防止多个接口同时发起握手
let handshakePromise = null;

/**
 * 格式化服务端传来的 raw Base64 格式公钥为 JSEncrypt 支持的 PEM 格式
 */
function formatPublicKey(rawKey) {
  return `-----BEGIN PUBLIC KEY-----\n${rawKey}\n-----END PUBLIC KEY-----`;
}

/**
 * 执行非对称协商与密钥握手 (Envelope Encryption Handshake)
 */
async function performHandshake() {
  try {
    // 1. 获取后端 RSA 公钥
    const keyRes = await axios.get(`${BASE_URL}/api/auth/public-key`);
    if (!keyRes.data.success) {
      throw new Error('获取服务端公钥失败');
    }
    const rawPublicKey = keyRes.data.publicKey;

    // 2. 本地生成随机 16字节 AES 密钥和 16字节 IV
    const rawKey = CryptoJS.lib.WordArray.random(16);
    const rawIv = CryptoJS.lib.WordArray.random(16);

    // 转 Base64 字符串用于 RSA 加密传输
    const aesKeyBase64 = CryptoJS.enc.Base64.stringify(rawKey);
    const aesIvBase64 = CryptoJS.enc.Base64.stringify(rawIv);

    // 3. 使用 RSA 公钥加密 AES 密钥和 IV
    const encryptor = new JSEncrypt();
    encryptor.setPublicKey(formatPublicKey(rawPublicKey));

    const encryptedKey = encryptor.encrypt(aesKeyBase64);
    const encryptedIv = encryptor.encrypt(aesIvBase64);

    if (!encryptedKey || !encryptedIv) {
      throw new Error('RSA 加密客户端密钥失败');
    }

    // 4. 提交给后端握手交换接口
    const handshakeRes = await axios.post(`${BASE_URL}/api/auth/handshake`, {
      clientAesKeyEncrypted: encryptedKey,
      clientIvEncrypted: encryptedIv,
    });

    if (handshakeRes.data.success) {
      sessionId = handshakeRes.data.sessionId;
      aesKey = rawKey;
      aesIv = rawIv;
      console.log('API信封加解密通道握手协商成功，会话 ID:', sessionId);
    } else {
      throw new Error(handshakeRes.data.message || '握手协议失败');
    }
  } catch (err) {
    console.error('密钥协商握手异常:', err);
    handshakePromise = null; // 重置以允许下一次重试
    throw err;
  }
}

/**
 * 确保已经建立了密钥会话，如果没有，发起协商
 */
async function ensureSession() {
  if (sessionId && aesKey && aesIv) {
    return;
  }
  if (!handshakePromise) {
    handshakePromise = performHandshake();
  }
  return handshakePromise;
}

// ==========================================
// Axios 请求拦截器 (加密)
// ==========================================
api.interceptors.request.use(async (config) => {
  // 1. 如果是握手协商接口本身，直接放行明文
  if (config.url.includes('/api/auth/')) {
    return config;
  }

  // 2. 确保对称密钥已协商完毕
  await ensureSession();

  // 3. 注入 X-Session-Id 头部，供服务端索引密钥
  config.headers['X-Session-Id'] = sessionId;

  // 4. 对 POST/PUT 等包含 Request Body 的接口进行加密
  if (config.data && typeof config.data === 'object') {
    const rawJson = JSON.stringify(config.data);
    
    // 使用 AES-128-CBC 模式进行对称加密
    const encrypted = CryptoJS.AES.encrypt(rawJson, aesKey, {
      iv: aesIv,
      mode: CryptoJS.mode.CBC,
      padding: CryptoJS.pad.Pkcs7,
    });

    const cipherText = encrypted.toString(); // 得到 Base64 编码的密文
    
    // 用密文包裹替换原始 Request Body
    config.data = {
      encryptedData: cipherText,
    };
  }
  
  return config;
}, (error) => {
  return Promise.reject(error);
});

// ==========================================
// Axios 响应拦截器 (解密)
// ==========================================
api.interceptors.response.use((response) => {
  // 1. 如果是握手相关接口，不作解密
  if (response.config.url.includes('/api/auth/')) {
    return response;
  }

  // 2. 判断返回报文是否为加密结构
  if (response.data && response.data.encryptedData) {
    const cipherText = response.data.encryptedData;
    
    try {
      // 对称解密
      const decrypted = CryptoJS.AES.decrypt(cipherText, aesKey, {
        iv: aesIv,
        mode: CryptoJS.mode.CBC,
        padding: CryptoJS.pad.Pkcs7,
      });

      const plainText = decrypted.toString(CryptoJS.enc.Utf8);
      if (!plainText) {
        throw new Error('解密结果为空字符，可能密钥不匹配');
      }

      // 将还原的明文 JSON 转为对象，重写回 response.data
      response.data = JSON.parse(plainText);
    } catch (err) {
      console.error('响应报文解密失败，怀疑密钥已失效:', err);
      // 清空本地会话，下次请求时会自动重新发起握手
      sessionId = null;
      aesKey = null;
      aesIv = null;
      handshakePromise = null;
      throw new Error('响应解密失败，连接安全性受损。已清除失效会话，请重试！');
    }
  }

  return response;
}, (error) => {
  return Promise.reject(error);
});

export default api;
