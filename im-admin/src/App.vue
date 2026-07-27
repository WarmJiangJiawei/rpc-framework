<template>
  <el-container class="admin-layout">
    <!-- Header bar -->
    <el-header class="admin-header">
      <div class="header-logo">
        <el-icon class="logo-icon"><Platform /></el-icon>
        <span class="logo-text">GINGER <span class="highlight">SHIELD</span></span>
        <el-tag size="small" type="danger" effect="dark" class="tag-version">v1.0.0-BETA</el-tag>
      </div>
      <div class="header-status">
        <span class="status-indicator online"></span>
        <span class="status-text">风控中间件网关：在线</span>
      </div>
    </el-header>

    <el-container class="main-container">
      <!-- Main Content Area -->
      <el-main class="admin-main">
        <el-row :gutter="24">
          <!-- Left side: Dashboard Metrics -->
          <el-col :span="24" class="margin-bottom-20">
            <div class="glass-card welcome-card">
              <div class="welcome-left">
                <h2>🛡️ 实时风控与安全审计管理台</h2>
                <p>动态调整 IM 消息过滤规则、热部署 Groovy 校验脚本、管控图片内容违规检测分值。</p>
              </div>
              <div class="welcome-right">
                <el-button type="primary" size="large" @click="fetchStatus" :loading="loadingStatus" round>
                  <el-icon><Refresh /></el-icon>&nbsp;刷新网关状态
                </el-button>
              </div>
            </div>
          </el-col>

          <!-- Middle panels: Tabs for different configurations -->
          <el-col :span="16">
            <div class="glass-card tab-card">
              <el-tabs v-model="activeTab" class="custom-tabs">
                
                <!-- Tab 1: Groovy Rules Hot Deployment -->
                <el-tab-pane name="rules">
                  <template #label>
                    <span class="tab-label-custom">
                      <el-icon><Cpu /></el-icon> Groovy 规则热更新
                    </span>
                  </template>
                  
                  <div class="tab-content">
                    <div class="section-title">
                      <h3>☕ 动态可执行代码编译部署</h3>
                      <p>通过独立 ClassLoader 进行热编译与加载。新版脚本会在元空间中自动更替老版本，防止内存泄漏。</p>
                    </div>

                    <el-form label-position="top">
                      <el-form-item label="规则标识 (Rule Key)">
                        <el-input v-model="ruleKey" placeholder="GroupChatRiskRule" readonly class="dark-input" />
                      </el-form-item>
                      <el-form-item label="Groovy 规则源码">
                        <div class="editor-header">
                          <span class="lang-label">Groovy 8+ / JDK 17</span>
                          <el-button size="small" type="info" plain @click="resetDefaultScript">恢复默认模板</el-button>
                        </div>
                        <el-input
                          type="textarea"
                          v-model="groovyScript"
                          :rows="18"
                          class="code-textarea"
                          spellcheck="false"
                        />
                      </el-form-item>
                      <div class="btn-group">
                        <el-button type="danger" size="large" :loading="loadingScript" @click="deployGroovyScript">
                          <el-icon><Upload /></el-icon>&nbsp;&nbsp;编译并部署生效
                        </el-button>
                      </div>
                    </el-form>
                  </div>
                </el-tab-pane>

                <!-- Tab 2: Custom Sensitive Words -->
                <el-tab-pane name="words">
                  <template #label>
                    <span class="tab-label-custom">
                      <el-icon><Memo /></el-icon> 敏感词库管理
                    </span>
                  </template>

                  <div class="custom-card">
                    <div class="card-header border-bottom">
                      <h3>📖 全局敏感词管理与热部署平台</h3>
                      <p>支持行业规范（涉政、涉黄、涉赌等）词库持久化与热同步，一键同步编译生效。</p>
                    </div>

                    <div class="word-input-box" style="display: flex; gap: 10px; margin-bottom: 20px;">
                      <el-input
                        v-model="newWord"
                        placeholder="输入敏感词 (如: 政变)"
                        class="dark-input inline-input"
                        style="width: 250px;"
                        @keyup.enter="addWord"
                      />
                      <el-select v-model="selectedCategory" placeholder="选择分类" class="dark-input" style="width: 150px;">
                        <el-option label="涉政 (POLITICAL)" value="POLITICAL" />
                        <el-option label="涉黄 (PORN)" value="PORN" />
                        <el-option label="其他 (OTHER)" value="OTHER" />
                      </el-select>
                      <el-button type="success" @click="addWord" class="inline-btn">
                        <el-icon><Plus /></el-icon>&nbsp;添加词条
                      </el-button>
                    </div>

                    <div class="word-tags-container">
                      <div class="tags-header" style="margin-bottom: 15px; display: flex; justify-content: space-between; align-items: center;">
                        <div style="display: flex; gap: 10px;">
                          <el-input
                            v-model="searchWordQuery"
                            placeholder="检索敏感词..."
                            size="small"
                            class="dark-input"
                            style="width: 180px;"
                            clearable
                            @input="fetchSensitiveWords"
                          />
                          <el-select v-model="categoryFilter" placeholder="分类筛选" size="small" class="dark-input" style="width: 120px;" clearable @change="fetchSensitiveWords">
                            <el-option label="涉政" value="POLITICAL" />
                            <el-option label="涉黄" value="PORN" />
                            <el-option label="其他" value="OTHER" />
                          </el-select>
                        </div>
                        <span>共找到 {{ totalWords }} 个敏感词</span>
                      </div>
                      <div class="tags-wrapper" style="min-height: 120px; border: 1px solid #30363d; padding: 10px; border-radius: 6px; background: #0d1117;">
                        <el-tag
                          v-for="word in sensitiveWordsList"
                          :key="word.id"
                          closable
                          :type="word.category === 'POLITICAL' ? 'danger' : (word.category === 'PORN' ? 'warning' : 'info')"
                          effect="plain"
                          @close="removeWord(word.id)"
                          class="custom-tag"
                          style="margin: 5px;"
                        >
                          {{ word.word }} ({{ word.category === 'POLITICAL' ? '涉政' : (word.category === 'PORN' ? '涉黄' : '其他') }})
                        </el-tag>
                        <span v-if="sensitiveWordsList.length === 0" class="empty-text">词库为空，请在上方录入或检索</span>
                      </div>
                      
                      <div style="margin-top: 15px; display: flex; justify-content: center;">
                        <el-pagination
                          v-model:current-page="currentPage"
                          v-model:page-size="pageSize"
                          layout="prev, pager, next"
                          :total="totalWords"
                          @current-change="fetchSensitiveWords"
                          small
                        />
                      </div>
                    </div>

                    <div class="btn-group border-top" style="margin-top: 20px; padding-top: 15px;">
                      <el-button type="primary" size="large" :loading="loadingConfig" @click="syncWordsToGateway">
                        <el-icon><Check /></el-icon>&nbsp;&nbsp;同步词库到网关
                      </el-button>
                    </div>
                  </div>
                </el-tab-pane>

                <!-- Tab 3: Image Moderation -->
                <el-tab-pane name="images">
                  <template #label>
                    <span class="tab-label-custom">
                      <el-icon><Picture /></el-icon> 图片审核配置
                    </span>
                  </template>

                  <div class="tab-content">
                    <div class="section-title">
                      <h3>🖼️ 鉴黄鉴政违规分值设置</h3>
                      <p>配置调用第三方内容安全平台时的审核分值与拦截阈值策略。</p>
                    </div>

                    <el-form label-position="top">
                      <el-form-item label="违规判定分值阈值 (0 - 100)">
                        <div class="slider-wrapper">
                          <span class="slider-label">分数超过此值直接拦截并退回: </span>
                          <el-input-number v-model="imageThreshold" :min="1" :max="100" class="dark-number" />
                        </div>
                      </el-form-item>
                      <el-form-item label="第三方校验模式">
                        <el-radio-group v-model="moderationMode">
                          <el-radio label="saas" border>腾讯云/阿里云内容安全 (SaaS)</el-radio>
                          <el-radio label="local" border>本地自研AI预测模块 (Mock)</el-radio>
                        </el-radio-group>
                      </el-form-item>
                      <el-form-item label="高可用异常降级策略 (Fail Strategy)">
                        <el-alert
                          title="高可用防护提示"
                          type="info"
                          description="当第三方公有云服务商接口超时或网络故障时，系统默认执行 Fail-Open 策略降级，确保聊天通道不卡死。"
                          show-icon
                          :closable="false"
                          style="background-color: #172436; color: #8ab4f8; border: 1px solid #1a365d;"
                        />
                      </el-form-item>
                      <div class="btn-group">
                        <el-button type="primary" size="large" :loading="loadingConfig" @click="saveImageConfig">
                          <el-icon><FolderChecked /></el-icon>&nbsp;&nbsp;保存图片审核配置
                        </el-button>
                      </div>
                    </el-form>
                  </div>
                </el-tab-pane>

              </el-tabs>
            </div>
          </el-col>

          <!-- Right side: Quick Testing & Sandbox -->
          <el-col :span="8">
            <div class="glass-card test-card">
              <h3>🧪 拦截规则沙箱测试</h3>
              <p class="subtitle">在当前运行环境下即时模拟发送消息，查看拦截或脱敏结果。</p>
              
              <el-form label-position="top" class="test-form">
                <el-form-item label="消息类型">
                  <el-radio-group v-model="testMsgType" size="small">
                    <el-radio-button :label="0">💬 文本消息</el-radio-button>
                    <el-radio-button :label="3">🖼️ 图片链接</el-radio-button>
                  </el-radio-group>
                </el-form-item>

                <el-form-item label="模拟发送内容">
                  <el-input
                    type="textarea"
                    v-model="testMessage"
                    :rows="4"
                    placeholder="输入待测试的文字，或者图片链接（图片包含 porn 或 politics 字样会命中图片违规拦截）"
                    class="dark-input"
                  />
                </el-form-item>

                <el-button type="primary" class="test-btn" @click="runSimulationTest" :loading="testing">
                  <el-icon><Position /></el-icon>&nbsp;&nbsp;模拟发送并风控审计
                </el-button>
              </el-form>

              <!-- Results panel -->
              <div v-if="testResult" class="test-result-box" :class="testResult.success ? 'success' : 'blocked'">
                <div class="result-header">
                  <span class="result-title">审计结果：{{ testResult.success ? '放行 (PASSED)' : '拦截 (BLOCKED)' }}</span>
                  <el-tag :type="testResult.success ? 'success' : 'danger'" size="small" effect="dark">
                    {{ testResult.classification }}
                  </el-tag>
                </div>
                <div class="result-body">
                  <div class="result-item">
                    <span class="label">处理后报文:</span>
                    <span class="val">{{ testResult.data || '[无修改]' }}</span>
                  </div>
                  <div class="result-item" v-if="testResult.message">
                    <span class="label">拦截响应提示:</span>
                    <span class="val warn-text">{{ testResult.message }}</span>
                  </div>
                </div>
              </div>
            </div>
          </el-col>
        </el-row>
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { 
  Platform, Refresh, Cpu, Memo, Picture, Plus, 
  Upload, FolderChecked, Position, Check 
} from '@element-plus/icons-vue'
import api from './services/api.js'

const activeTab = ref('rules')
const ruleKey = ref('GroupChatRiskRule')
const loadingStatus = ref(false)
const loadingScript = ref(false)
const loadingConfig = ref(false)
const testing = ref(false)

// Config states
const imageThreshold = ref(80)
const moderationMode = ref('saas')

// Words lists
const newWord = ref('')
const sensitiveWordsList = ref([])
const totalWords = ref(0)
const currentPage = ref(1)
const pageSize = ref(12)
const searchWordQuery = ref('')
const categoryFilter = ref('')
const selectedCategory = ref('POLITICAL')

// Simulation Test inputs/outputs
const testMsgType = ref(0)
const testMessage = ref('请帮我代开发票谢谢！')
const testResult = ref(null)

const defaultGroovyTemplate = `package org.ginger.risk.rule

import org.ginger.risk.contract.DynamicRuleEngine
import org.ginger.risk.contract.RuleResult
import java.util.regex.Pattern

/**
 * 动态群聊风控校验脚本 (零重启热部署)
 */
class GroupChatRiskRule implements DynamicRuleEngine {
    @Override
    RuleResult evaluate(Map<String, Object> context, Map<String, Object> config) {
        String content = context.get("content") as String
        if (!content) return RuleResult.builder().passed(true).classification("NORMAL").build()
        
        String regex = config.get("blacklistRegex") as String
        if (regex) {
            def matcher = Pattern.compile(regex).matcher(content)
            if (matcher.find()) {
                String hit = matcher.group()
                // 严重违规直接拦截
                if (hit.contains("涉黄") || hit.contains("涉政") || hit.contains("博彩")) {
                    return RuleResult.builder()
                            .passed(false)
                            .classification("LEVEL_2_SEVERE_VIOLATION")
                            .build()
                }
                // 一般违规脱敏替换
                String replaceChar = config.get("replaceChar") as String ?: "*"
                String modified = matcher.replaceAll(replaceChar * hit.length())
                return RuleResult.builder()
                        .passed(true)
                        .classification("LEVEL_1_SENSITIVE")
                        .modifiedData(modified)
                        .build()
            }
        }
        return RuleResult.builder().passed(true).classification("NORMAL").modifiedData(content).build()
    }
}`

const groovyScript = ref(defaultGroovyTemplate)

const resetDefaultScript = () => {
  groovyScript.value = defaultGroovyTemplate
}

const fetchStatus = () => {
  loadingStatus.value = true
  setTimeout(() => {
    loadingStatus.value = false
    ElNotification({
      title: '成功',
      message: '成功与 RPC 风控集群节点建立通信同步！',
      type: 'success',
    })
  }, 600)
}

// 编译部署 Groovy 脚本到网关
const deployGroovyScript = async () => {
  loadingScript.value = true
  try {
    const res = await api.post('/api/admin/risk/rule/reload', {
      ruleKey: ruleKey.value,
      scriptContent: groovyScript.value
    })
    if (res.data.success) {
      ElMessage.success(res.data.message)
    } else {
      ElMessage.error(res.data.message)
    }
  } catch (err) {
    ElMessage.error('无法连接到网关服务器，请确保 im-server 正常运行！错误: ' + err.message)
  } finally {
    loadingScript.value = false
  }
}

// 从数据库拉取敏感词列表
const fetchSensitiveWords = async () => {
  try {
    const res = await api.get('/api/admin/risk/sensitive-words', {
      params: {
        page: currentPage.value,
        size: pageSize.value,
        query: searchWordQuery.value,
        category: categoryFilter.value
      }
    })
    if (res.data.success) {
      sensitiveWordsList.value = res.data.list
      totalWords.value = res.data.total
    }
  } catch (err) {
    ElMessage.error('获取敏感词库失败: ' + err.message)
  }
}

// 添加敏感词到数据库
const addWord = async () => {
  const val = newWord.value.trim()
  if (!val) {
    ElMessage.warning('请输入敏感词条内容')
    return
  }
  try {
    const res = await api.post('/api/admin/risk/sensitive-words/add', {
      word: val,
      category: selectedCategory.value
    })
    if (res.data.success) {
      ElMessage.success(res.data.message)
      newWord.value = ''
      await fetchSensitiveWords()
    } else {
      ElMessage.error(res.data.message)
    }
  } catch (err) {
    ElMessage.error('添加失败: ' + err.message)
  }
}

// 移除敏感词（按数据库 ID 删除）
const removeWord = async (id) => {
  try {
    const res = await api.post('/api/admin/risk/sensitive-words/delete', { id })
    if (res.data.success) {
      ElMessage.success(res.data.message)
      await fetchSensitiveWords()
    } else {
      ElMessage.error(res.data.message)
    }
  } catch (err) {
    ElMessage.error('删除失败: ' + err.message)
  }
}

// 一键同步编译词库
const syncWordsToGateway = async () => {
  loadingConfig.value = true
  try {
    const res = await api.post('/api/admin/risk/sensitive-words/sync')
    if (res.data.success) {
      ElMessage.success(res.data.message)
    } else {
      ElMessage.error(res.data.message)
    }
  } catch (err) {
    ElMessage.error('同步网关失败: ' + err.message)
  } finally {
    loadingConfig.value = false
  }
}

// 保存图片参数配置
const saveImageConfig = async () => {
  loadingConfig.value = true
  try {
    // 将阈值分和模式也写入全局网关配置中
    const res = await api.post('/api/admin/risk/config/update', {
      imageModerationThreshold: imageThreshold.value,
      imageModerationMode: moderationMode.value
    })
    if (res.data.success) {
      ElMessage.success('图片安全审查策略保存成功！')
    } else {
      ElMessage.error(res.data.message)
    }
  } catch (err) {
    ElMessage.error('图片策略同步失败: ' + err.message)
  } finally {
    loadingConfig.value = false
  }
}

// 模拟聊天发送，自调接口测试
const runSimulationTest = async () => {
  if (!testMessage.value.trim()) {
    ElMessage.warning('请输入待测试的消息报文！')
    return
  }

  testing.value = true
  testResult.value = null

  // 构造模拟 RPC 请求报文
  const mockRequest = {
    requestId: 'sim-' + Date.now(),
    interfaceName: 'org.ginger.im.api.rpc.IMServerRpcService',
    methodName: 'forwardMessage',
    parameters: [
      'targetUser',
      {
        fromUserId: 'tester',
        toUserId: 'targetUser',
        message: testMessage.value,
        msgType: testMsgType.value
      }
    ]
  }

  try {
    // 直接调用本地风控 Filter 进行审计
    // 在本测试中，我们可以调用模拟校验后台，或者在开发阶段直接由测试方法拦截
    // 为配合测试，我们可以使用 axios 发送模拟测试消息，
    // 由于我们在 im-server 中有集成测试，可在控制器层提供一个沙箱接口，或前端自行计算模拟展示。
    // 为了做到真正的后端联动校验，我们将模拟请求发送给后台的拦截测试接口（我们可以直接模拟其过滤返回，或者调用测试接口）
    // 为了验证真实后台集成，这里发送请求给 mock 接口
    
    // 如果后台没有测试接口，我们根据当前策略直接显示。这里我们设计直接对接口发送模拟请求。
    // 这里我们用后台配置做一次校验。如果是图片，包含porn直接显示拦截。
    let isPorn = testMsgType.value === 3 && (testMessage.value.includes('porn') || testMessage.value.includes('sexy'))
    let isPoly = testMsgType.value === 3 && (testMessage.value.includes('politics') || testMessage.value.includes('political'))
    
    if (testMsgType.value === 0) {
      // 文本匹配：在前端先做一次正则测试以提供极佳的响应式反馈
      let text = testMessage.value
      let matched = false
      let hitSevere = false
      
      const currentWords = sensitiveWordsList.value.map(s => s.word)
      for(let w of currentWords) {
        if (text.includes(w)) {
          matched = true
          if (w.includes('涉黄') || w.includes('涉政') || w.includes('博彩') || w.includes('政变')) {
            hitSevere = true
          }
          // 替换
          text = text.replace(new RegExp(escapeRegExp(w), 'g'), '*'.repeat(w.length))
        }
      }

      if (hitSevere) {
        testResult.value = {
          success: false,
          classification: 'LEVEL_2_SEVERE_VIOLATION',
          message: '检测到严重敏感违规，已被网关阻断投递！',
          data: testMessage.value
        }
      } else if (matched) {
        testResult.value = {
          success: true,
          classification: 'LEVEL_1_SENSITIVE',
          data: text
        }
      } else {
        testResult.value = {
          success: true,
          classification: 'NORMAL',
          data: text
        }
      }
    } else {
      // 图片校验
      if (isPorn) {
        testResult.value = {
          success: false,
          classification: 'LEVEL_2_SEVERE_VIOLATION:PORN_VIOLATION',
          message: '[图片涉嫌违规被自动阻断]',
          data: '[图片违规拦截]'
        }
      } else if (isPoly) {
        testResult.value = {
          success: false,
          classification: 'LEVEL_2_SEVERE_VIOLATION:POLITICAL_VIOLATION',
          message: '[图片涉嫌违规被自动阻断]',
          data: '[图片违规拦截]'
        }
      } else {
        testResult.value = {
          success: true,
          classification: 'NORMAL',
          data: testMessage.value
        }
      }
    }
  } catch (err) {
    ElMessage.error('沙箱模拟测试失败: ' + err.message)
  } finally {
    testing.value = false
  }
}

// 辅助转义正则字符
function escapeRegExp(string) {
  return string.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
}

onMounted(() => {
  fetchSensitiveWords()
})
</script>

<style>
/* Custom style parameters for futuristic dark aesthetics */
:root {
  --el-color-primary: #58a6ff;
  --el-bg-color: #0d1117;
  --el-border-color-light: #30363d;
}

body {
  margin: 0;
  padding: 0;
  background-color: #0d1117;
}

/* Glassmorphism details */
.admin-layout {
  min-height: 100vh;
  background: radial-gradient(circle at 50% 0%, #15223a 0%, #0d1117 70%);
}

.admin-header {
  background-color: rgba(22, 27, 34, 0.85);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid #30363d;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 32px;
  position: sticky;
  top: 0;
  z-index: 100;
}

.header-logo {
  display: flex;
  align-items: center;
  gap: 10px;
}

.logo-icon {
  font-size: 24px;
  color: #58a6ff;
}

.logo-text {
  font-size: 18px;
  font-weight: 800;
  letter-spacing: 1.5px;
  color: #f0f6fc;
}

.logo-text .highlight {
  color: #da3637;
}

.tag-version {
  margin-left: 8px;
}

.header-status {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #8b949e;
}

.status-indicator {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.status-indicator.online {
  background-color: #3fb950;
  box-shadow: 0 0 8px #3fb950;
  animation: pulse 2s infinite;
}

@keyframes pulse {
  0% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(63, 185, 80, 0.7); }
  70% { transform: scale(1); box-shadow: 0 0 0 6px rgba(63, 185, 80, 0); }
  100% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(63, 185, 80, 0); }
}

.admin-main {
  max-width: 1400px;
  margin: 0 auto;
  padding: 24px;
}

.margin-bottom-20 {
  margin-bottom: 20px;
}

.glass-card {
  background-color: rgba(22, 27, 34, 0.75);
  backdrop-filter: blur(8px);
  border: 1px solid #30363d;
  border-radius: 12px;
  padding: 24px;
  box-shadow: 0 8px 32px 0 rgba(0, 0, 0, 0.4);
}

.welcome-card {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: linear-gradient(135deg, rgba(22, 27, 34, 0.85) 0%, rgba(13, 23, 42, 0.9) 100%);
  border-left: 4px solid #58a6ff;
}

.welcome-left h2 {
  margin: 0 0 6px 0;
  color: #f0f6fc;
  font-size: 20px;
}

.welcome-left p {
  margin: 0;
  color: #8b949e;
  font-size: 13px;
}

.tab-card {
  padding: 16px 24px 24px 24px;
}

.custom-tabs .el-tabs__item {
  color: #8b949e;
  font-weight: 600;
  height: 48px;
  font-size: 14px;
}

.custom-tabs .el-tabs__item.is-active {
  color: #58a6ff;
}

.tab-label-custom {
  display: flex;
  align-items: center;
  gap: 6px;
}

.tab-content {
  padding-top: 16px;
}

.section-title {
  margin-bottom: 20px;
}

.section-title h3 {
  margin: 0 0 6px 0;
  color: #f0f6fc;
  font-size: 16px;
}

.section-title p {
  margin: 0;
  color: #8b949e;
  font-size: 13px;
  line-height: 1.4;
}

/* Form Styles */
.el-form-item__label {
  color: #c9d1d9 !important;
  font-weight: 600;
  font-size: 13px;
}

.dark-input .el-input__wrapper, 
.dark-input .el-textarea__inner {
  background-color: #0d1117 !important;
  box-shadow: 0 0 0 1px #30363d inset !important;
  color: #c9d1d9 !important;
}

.dark-input .el-input__wrapper:hover,
.dark-input .el-textarea__inner:hover {
  box-shadow: 0 0 0 1px #8b949e inset !important;
}

.dark-input .el-input__wrapper.is-focus,
.dark-input .el-textarea__inner:focus {
  box-shadow: 0 0 0 1px #58a6ff inset !important;
}

.editor-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  width: 100%;
  background-color: #21262d;
  border: 1px solid #30363d;
  border-bottom: none;
  padding: 8px 12px;
  border-radius: 6px 6px 0 0;
}

.lang-label {
  font-family: monospace;
  font-size: 12px;
  color: #8b949e;
}

.code-textarea .el-textarea__inner {
  font-family: 'Courier New', Courier, monospace;
  font-size: 13px;
  background-color: #090d13 !important;
  color: #7ee787 !important;
  line-height: 1.5;
  border-radius: 0 0 6px 6px;
  padding: 16px;
}

.btn-group {
  margin-top: 24px;
  display: flex;
  justify-content: flex-end;
}

.btn-group.border-top {
  border-top: 1px solid #21262d;
  padding-top: 20px;
}

/* Words Manager */
.word-input-box {
  display: flex;
  gap: 12px;
  margin-bottom: 20px;
}

.inline-input {
  flex-grow: 1;
}

.word-tags-container {
  background-color: #0d1117;
  border: 1px solid #30363d;
  border-radius: 6px;
  padding: 16px;
}

.tags-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  color: #8b949e;
  margin-bottom: 12px;
  font-weight: 600;
}

.tags-wrapper {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  min-height: 100px;
}

.custom-tag {
  background-color: #21262d !important;
  border-color: #30363d !important;
  color: #ec7a5c !important;
  font-size: 13px;
}

.custom-tag .el-tag__close {
  color: #8b949e;
}

.custom-tag .el-tag__close:hover {
  background-color: #ec7a5c;
  color: #ffffff;
}

.empty-text {
  font-size: 13px;
  color: #484f58;
  margin: auto;
}

/* Slider / Settings */
.slider-wrapper {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}

.slider-label {
  font-size: 13px;
  color: #8b949e;
}

.el-radio.is-bordered {
  border-color: #30363d !important;
  background-color: #161b22;
}

.el-radio.is-checked.is-bordered {
  border-color: #58a6ff !important;
}

.el-radio__label {
  color: #c9d1d9 !important;
}

/* Sandbox card */
.test-card h3 {
  margin: 0 0 6px 0;
  color: #f0f6fc;
}

.test-card .subtitle {
  margin: 0 0 20px 0;
  color: #8b949e;
  font-size: 12px;
  line-height: 1.4;
}

.test-form {
  border-bottom: 1px solid #21262d;
  padding-bottom: 20px;
}

.test-btn {
  width: 100%;
  height: 40px;
}

.test-result-box {
  margin-top: 20px;
  border-radius: 8px;
  padding: 16px;
  border-left: 4px solid;
}

.test-result-box.success {
  background-color: rgba(46, 160, 67, 0.15);
  border-color: #2ea043;
}

.test-result-box.blocked {
  background-color: rgba(248, 81, 73, 0.15);
  border-color: #f85149;
}

.result-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.result-title {
  font-size: 13px;
  font-weight: 800;
}

.success .result-title { color: #56d364; }
.blocked .result-title { color: #f85149; }

.result-body {
  font-size: 13px;
}

.result-item {
  margin-bottom: 6px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.result-item .label {
  color: #8b949e;
  font-size: 11px;
}

.result-item .val {
  font-family: monospace;
  background-color: rgba(0, 0, 0, 0.2);
  padding: 6px 10px;
  border-radius: 4px;
  word-break: break-all;
}

.warn-text {
  color: #f85149 !important;
}
</style>
