<template>
  <div class="enterprise-studio">
    <!-- 顶部大厂级 Top Bar 状态与指标全景 -->
    <header class="studio-header">
      <div class="header-brand">
        <div class="brand-icon">
          <el-icon :size="18"><Cpu /></el-icon>
        </div>
        <div class="brand-text">
          <h2>全网风控策略指挥中台 <span class="env-badge">Production Cluster</span></h2>
          <p>Real-time Groovy Dynamic Policy Engine & Hot-Deployment Studio</p>
        </div>
      </div>

      <div class="header-stats">
        <div class="stat-pill">
          <span class="stat-dot pulse"></span>
          <span class="stat-label">管线状态</span>
          <span class="stat-val text-success">{{ activeRulesCount }} / {{ ruleList.length }} 激活</span>
        </div>
        <div class="stat-divider"></div>
        <div class="stat-pill">
          <span class="stat-label">p99 关断延时</span>
          <span class="stat-val">0.38 ms</span>
        </div>
        <div class="stat-divider"></div>
        <div class="stat-pill">
          <span class="stat-label">网关同步率</span>
          <span class="stat-val">100% (4/4)</span>
        </div>
      </div>
    </header>

    <!-- 工作区：左侧策略矩阵 + 右侧 IDE 引擎与沙箱 -->
    <div class="studio-workspace">
      <!-- 左侧：风控策略管线矩阵 -->
      <aside class="pipeline-aside">
        <div class="aside-header">
          <span class="aside-title">策略管线矩阵 (Rules Matrix)</span>
          <el-button type="primary" size="small" class="btn-create" @click="openCreateModal">
            <el-icon><Plus /></el-icon> 新建策略
          </el-button>
        </div>

        <div class="pipeline-scroll">
          <div 
            v-for="rule in ruleList" 
            :key="rule.ruleKey" 
            class="rule-card-item"
            :class="{ selected: activeRule.ruleKey === rule.ruleKey }"
            @click="selectRule(rule)"
          >
            <div class="rule-item-top">
              <span class="rule-name">{{ rule.ruleName }}</span>
              <el-switch 
                v-model="rule.status" 
                :active-value="1" 
                :inactive-value="0" 
                size="small"
                @change="(val) => handleStatusToggle(rule, val)" 
                @click.stop
              />
            </div>
            <div class="rule-item-bottom">
              <span class="rule-key-code">{{ rule.ruleKey }}</span>
              <div class="rule-badges">
                <span class="badge-action" :class="rule.actionType ? rule.actionType.toLowerCase() : 'reject'">
                  {{ rule.actionType || 'REJECT' }}
                </span>
                <span class="badge-status" :class="rule.status === 1 ? 'active' : 'disabled'">
                  {{ rule.status === 1 ? 'LIVE' : 'OFF' }}
                </span>
              </div>
            </div>
          </div>
        </div>
      </aside>

      <!-- 中间/右侧：策略配置、VS Code 编辑器与沙箱终端 -->
      <main class="editor-main">
        <!-- 顶部分组工具栏 -->
        <div class="editor-header-bar">
          <div class="rule-identity">
            <el-tag type="primary" effect="dark" size="small" class="ver-tag">{{ activeRule.version || 'v1.0.0' }}</el-tag>
            <span class="rule-title-display">{{ activeRule.ruleName }}</span>
            <span class="rule-key-display">({{ activeRule.ruleKey }}.groovy)</span>
          </div>

          <div class="header-actions">
            <el-button size="small" class="btn-secondary" @click="openVersionHistoryModal">
              <el-icon><Clock /></el-icon> 变更历史/回滚
            </el-button>

            <el-button size="small" type="danger" plain class="btn-secondary" @click="handleDeleteRule">
              <el-icon><Delete /></el-icon> 删除
            </el-button>

            <el-button size="small" type="primary" class="btn-deploy" :loading="saveLoading" @click="submitSaveAndReload">
              <el-icon><Upload /></el-icon> 🚀 发布到集群网关
            </el-button>
          </div>
        </div>

        <!-- 策略元数据属性行 -->
        <div class="metadata-bar">
          <div class="meta-field">
            <span class="field-label">策略 Key:</span>
            <input v-model="activeRule.ruleKey" disabled class="meta-input code" />
          </div>

          <div class="meta-field">
            <span class="field-label">处置动作:</span>
            <select v-model="activeRule.actionType" class="meta-select">
              <option value="REJECT">🛑 REJECT (强行关断阻断)</option>
              <option value="WARN">⚠️ WARN (告警打标放行)</option>
              <option value="SILENT_DROP">👻 SILENT_DROP (静默丢弃)</option>
              <option value="REVIEW">📋 REVIEW (转人工审计)</option>
            </select>
          </div>

          <div class="meta-field flex-1">
            <span class="field-label">业务描述:</span>
            <input v-model="activeRule.description" placeholder="策略描述..." class="meta-input" />
          </div>
        </div>

        <!-- 编辑器与沙箱上下分栏 -->
        <div class="editor-split">
          <!-- 上半区：VS Code 风格 Groovy 源码编辑器 -->
          <div class="code-editor-box">
            <div class="editor-body">
              <div class="gutter">
                <span v-for="n in lineCount" :key="n">{{ n }}</span>
              </div>
              <textarea 
                v-model="activeRule.scriptContent" 
                class="code-area" 
                spellcheck="false" 
                placeholder="// 在此编写基于 Groovy 的动态风控策略逻辑..."
              ></textarea>
            </div>
            <div class="editor-footer">
              <span>Engine: Groovy 4.0.19</span>
              <span>Metaspace GC: Isolated</span>
              <span class="sync-status">Cluster Sub: im:groovy:reload</span>
            </div>
          </div>

          <!-- 下半区：在线沙箱断点评估终端 -->
          <div class="sandbox-terminal-box">
            <div class="terminal-bar">
              <div class="term-left">
                <el-icon><VideoPlay /></el-icon>
                <span>沙箱运行评估终端 (Sandbox Execution Terminal)</span>
              </div>
              <el-button type="warning" size="small" class="btn-run" :loading="testLoading" @click="runTestSandbox">
                <el-icon><CaretRight /></el-icon> 执行评估测试
              </el-button>
            </div>

            <div class="terminal-content">
              <div class="input-row">
                <span class="prompt">$ payload =</span>
                <input v-model="testSampleText" placeholder="测试消息文本 Payload..." class="term-input" />
              </div>

              <div v-if="testResult.hasRun" class="trace-output" :class="{ fail: !testResult.passed }">
                <div class="trace-line">
                  <span class="t-tag">[TRACE]</span> Rule: <code>{{ activeRule.ruleKey }}</code> | Action: <code>{{ activeRule.actionType }}</code> | Latency: <code>{{ testResult.costMs }} ms</code>
                </div>
                <div class="trace-line result-text">
                  {{ testResult.resultText }}
                </div>
              </div>
            </div>
          </div>
        </div>
      </main>
    </div>

    <!-- 3. 版本快照历史与回滚 Dialog -->
    <el-dialog v-model="showVersionModal" title="📜 规则版本变更履历与防灾回滚" width="680px" class="dark-dialog">
      <el-table :data="versionHistory" border stripe size="small" v-loading="loadingVersions">
        <el-table-column prop="version" label="版本" width="90" align="center">
          <template #default="scope">
            <el-tag type="primary" size="small">{{ scope.row.version }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="operator" label="变更管理员" width="110" />
        <el-table-column prop="changeLog" label="变更说明" min-width="180" />
        <el-table-column prop="createdTime" label="发布时间" width="160" />
        <el-table-column label="操作" width="100" align="center" fixed="right">
          <template #default="scope">
            <el-button size="small" type="warning" plain @click="handleRollback(scope.row.id)">
              回滚至此
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <!-- 4. 新建自定义规则 Dialog -->
    <el-dialog v-model="showCreateModal" title="➕ 新建风控策略节点" width="500px">
      <el-form :model="createForm" label-width="100px">
        <el-form-item label="策略 Key" required>
          <el-input v-model="createForm.ruleKey" placeholder="例如: customRule1 (纯英文)" />
        </el-form-item>
        <el-form-item label="策略名称" required>
          <el-input v-model="createForm.ruleName" placeholder="例如: 专属文本合规过滤规则" />
        </el-form-item>
        <el-form-item label="业务描述">
          <el-input v-model="createForm.description" type="textarea" :rows="2" placeholder="简述业务背景" />
        </el-form-item>
        <el-form-item label="处置动作">
          <el-select v-model="createForm.actionType" style="width: 100%;">
            <el-option label="🛑 REJECT (强行阻断)" value="REJECT"></el-option>
            <el-option label="⚠️ WARN (警告标记)" value="WARN"></el-option>
            <el-option label="👻 SILENT_DROP (静默丢弃)" value="SILENT_DROP"></el-option>
            <el-option label="📋 REVIEW (转人工审计)" value="REVIEW"></el-option>
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreateModal = false">取消</el-button>
        <el-button type="primary" :loading="createLoading" @click="submitCreateRule">创建规则节点</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { 
  Cpu, Timer, Warning, Connection, Clock, 
  VideoPlay, CaretRight, Document, RefreshRight, Upload, Plus, Delete
} from '@element-plus/icons-vue';
import api from '../services/adminApi';

const saveLoading = ref(false);
const testLoading = ref(false);
const loadingVersions = ref(false);
const showVersionModal = ref(false);
const showCreateModal = ref(false);
const createLoading = ref(false);

const versionHistory = ref([]);
const ruleList = ref([]);

const activeRule = reactive({
  id: null,
  ruleKey: 'pornFilterRule',
  ruleName: '色情与低俗违法内容动态过滤规则',
  description: '严密核查涉嫌色情、淫秽、导流低俗信息的文本',
  actionType: 'REJECT',
  status: 1,
  version: 'v1.0.0',
  scriptContent: ''
});

const createForm = reactive({
  ruleKey: '',
  ruleName: '',
  description: '',
  actionType: 'REJECT'
});

const testSampleText = ref('全城同城看片裸聊加微信');
const testResult = reactive({
  hasRun: false,
  passed: true,
  resultText: '',
  costMs: 0
});

const activeRulesCount = computed(() => {
  return ruleList.value.filter(r => r.status === 1).length;
});

const lineCount = computed(() => {
  if (!activeRule.scriptContent) return 1;
  return activeRule.scriptContent.split('\n').length;
});

const selectRule = (rule) => {
  activeRule.id = rule.id;
  activeRule.ruleKey = rule.ruleKey;
  activeRule.ruleName = rule.ruleName;
  activeRule.description = rule.description;
  activeRule.actionType = rule.actionType || 'REJECT';
  activeRule.status = rule.status !== undefined ? rule.status : 1;
  activeRule.version = rule.version || 'v1.0.0';
  activeRule.scriptContent = rule.scriptContent;
};

const fetchRules = async () => {
  try {
    const res = await api.get('/api/admin/rules/list');
    if (res.data.success && res.data.rules) {
      ruleList.value = res.data.rules;
      if (ruleList.value.length > 0) {
        const found = ruleList.value.find(r => r.ruleKey === activeRule.ruleKey) || ruleList.value[0];
        selectRule(found);
      }
    }
  } catch (e) {}
};

const handleStatusToggle = async (rule, status) => {
  try {
    const res = await api.post(`/api/admin/rules/status?ruleKey=${rule.ruleKey}&status=${status}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      if (rule.ruleKey === activeRule.ruleKey) {
        activeRule.status = status;
      }
    } else {
      rule.status = status === 1 ? 0 : 1;
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    rule.status = status === 1 ? 0 : 1;
    ElMessage.error('更新规则状态失败');
  }
};

const openCreateModal = () => {
  createForm.ruleKey = 'customRule' + (ruleList.value.length + 1);
  createForm.ruleName = '自定义通用合规校验规则';
  createForm.description = '用户自定义添加的动态 Groovy 校验规则';
  createForm.actionType = 'REJECT';
  showCreateModal.value = true;
};

const submitCreateRule = async () => {
  if (!createForm.ruleKey || !createForm.ruleName) {
    ElMessage.warning('规则 Key 与规则名称不能为空');
    return;
  }
  const defaultScript = `class ${createForm.ruleKey.substring(0, 1).toUpperCase() + createForm.ruleKey.substring(1)} {\n    boolean evaluate(String text) {\n        if (text == null || text.trim().isEmpty()) return true;\n        def keywords = ["违规词1", "违规词2"];\n        for (kw in keywords) {\n            if (text.contains(kw)) return false;\n        }\n        return true;\n    }\n}`;
  
  createLoading.value = true;
  try {
    const res = await api.post('/api/admin/rules/save-and-reload', {
      ruleKey: createForm.ruleKey,
      ruleName: createForm.ruleName,
      description: createForm.description,
      actionType: createForm.actionType,
      scriptContent: defaultScript
    });
    createLoading.value = false;
    if (res.data.success) {
      ElMessage.success('自定义规则创建成功！');
      showCreateModal.value = false;
      activeRule.ruleKey = createForm.ruleKey;
      fetchRules();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    createLoading.value = false;
    ElMessage.error('创建规则失败');
  }
};

const handleDeleteRule = async () => {
  if (ruleList.value.length <= 1) {
    ElMessage.warning('至少需要保留 1 组风控规则节点，不可全部删除');
    return;
  }
  try {
    await ElMessageBox.confirm(`确定要永久删除规则 [${activeRule.ruleName} (${activeRule.ruleKey})] 吗？删除后将即刻从网关卸载。`, '删除规则确认', {
      confirmButtonText: '确定删除',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.post(`/api/admin/rules/delete?ruleKey=${activeRule.ruleKey}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      activeRule.ruleKey = '';
      fetchRules();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {}
};

const submitSaveAndReload = async () => {
  if (!activeRule.scriptContent) {
    ElMessage.warning('Groovy 脚本内容不能为空');
    return;
  }
  saveLoading.value = true;
  try {
    const res = await api.post('/api/admin/rules/save-and-reload', {
      ruleKey: activeRule.ruleKey,
      ruleName: activeRule.ruleName,
      description: activeRule.description,
      actionType: activeRule.actionType,
      scriptContent: activeRule.scriptContent
    });
    saveLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      fetchRules();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    saveLoading.value = false;
    ElMessage.error('发布失败: ' + (e.message || '网络异常'));
  }
};

const openVersionHistoryModal = async () => {
  showVersionModal.value = true;
  loadingVersions.value = true;
  try {
    const res = await api.get(`/api/admin/rules/versions?ruleKey=${activeRule.ruleKey}`);
    loadingVersions.value = false;
    if (res.data.success) {
      versionHistory.value = res.data.versions || [];
    }
  } catch (e) {
    loadingVersions.value = false;
  }
};

const handleRollback = async (versionId) => {
  try {
    await ElMessageBox.confirm('确定要将该风控规则回滚至此历史快照版本吗？上线规则将被即刻覆盖。', '版本回滚确认', {
      confirmButtonText: '确定回滚',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.post(`/api/admin/rules/rollback?versionId=${versionId}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showVersionModal.value = false;
      fetchRules();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {}
};

const runTestSandbox = async () => {
  testLoading.value = true;
  testResult.hasRun = false;
  try {
    const res = await api.post('/api/admin/rules/test-eval', {
      scriptContent: activeRule.scriptContent,
      sampleText: testSampleText.value
    });
    testLoading.value = false;
    testResult.hasRun = true;
    if (res.data.success) {
      testResult.passed = res.data.passed;
      testResult.resultText = res.data.resultText;
      testResult.costMs = res.data.costMs;
    } else {
      testResult.passed = false;
      testResult.resultText = res.data.message;
      testResult.costMs = res.data.costMs || 0;
    }
  } catch (e) {
    testLoading.value = false;
    ElMessage.error('测试运行异常');
  }
};

onMounted(() => {
  fetchRules();
});
</script>

<style scoped>
.enterprise-studio {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 110px);
  background-color: #0b0f19;
  color: #f8fafc;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid #1e293b;
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
}

/* 顶部指挥栏 */
.studio-header {
  height: 60px;
  background-color: #0f172a;
  border-bottom: 1px solid #1e293b;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}

.header-brand {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-icon {
  width: 36px;
  height: 36px;
  background: linear-gradient(135deg, #0284c7 0%, #0369a1 100%);
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #ffffff;
  box-shadow: 0 4px 12px rgba(2, 132, 199, 0.3);
}

.brand-text h2 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: #f8fafc;
  display: flex;
  align-items: center;
  gap: 10px;
}

.env-badge {
  font-size: 10px;
  background-color: #0284c7;
  color: #ffffff;
  padding: 2px 8px;
  border-radius: 12px;
  font-weight: 500;
}

.brand-text p {
  margin: 2px 0 0 0;
  font-size: 11px;
  color: #64748b;
}

.header-stats {
  display: flex;
  align-items: center;
}

.stat-pill {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
}

.stat-dot {
  width: 7px;
  height: 7px;
  background-color: #10b981;
  border-radius: 50%;
}

.stat-dot.pulse {
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.25);
}

.stat-label {
  color: #64748b;
}

.stat-val {
  font-weight: 600;
  color: #f1f5f9;
}

.text-success { color: #10b981; }

.stat-divider {
  width: 1px;
  height: 20px;
  background-color: #334155;
  margin: 0 18px;
}

/* 主工作区双栏 */
.studio-workspace {
  display: flex;
  flex: 1;
  min-height: 0;
}

/* 左侧策略矩阵列表 */
.pipeline-aside {
  width: 320px;
  background-color: #0f172a;
  border-right: 1px solid #1e293b;
  display: flex;
  flex-direction: column;
}

.aside-header {
  height: 48px;
  padding: 0 16px;
  border-bottom: 1px solid #1e293b;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.aside-title {
  font-size: 12px;
  font-weight: 600;
  color: #94a3b8;
  text-transform: uppercase;
  letter-spacing: 0.05em;
}

.btn-create {
  background-color: #0284c7;
  border-color: #0284c7;
  font-size: 11px;
}

.pipeline-scroll {
  flex: 1;
  overflow-y: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.rule-card-item {
  background-color: #1e293b;
  border: 1px solid #334155;
  border-radius: 8px;
  padding: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.rule-card-item:hover {
  border-color: #0284c7;
  background-color: #1e293b;
}

.rule-card-item.selected {
  border-color: #38bdf8;
  background-color: #0f172a;
  box-shadow: 0 0 0 1px #38bdf8;
}

.rule-item-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.rule-name {
  font-size: 13px;
  font-weight: 600;
  color: #f1f5f9;
}

.rule-item-bottom {
  margin-top: 8px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.rule-key-code {
  font-family: Monaco, Consolas, monospace;
  font-size: 11px;
  color: #64748b;
}

.rule-badges {
  display: flex;
  align-items: center;
  gap: 6px;
}

.badge-action {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 4px;
  font-weight: 600;
}

.badge-action.reject { background-color: #450a0a; color: #f87171; border: 1px solid #7f1d1d; }
.badge-action.warn { background-color: #451a03; color: #fbbf24; border: 1px solid #78350f; }
.badge-action.silent_drop { background-color: #1e293b; color: #94a3b8; border: 1px solid #475569; }
.badge-action.review { background-color: #172554; color: #60a5fa; border: 1px solid #1e3a8a; }

.badge-status {
  font-size: 10px;
  padding: 1px 5px;
  border-radius: 4px;
}

.badge-status.active { background-color: #064e3b; color: #34d399; }
.badge-status.disabled { background-color: #1e293b; color: #64748b; }

/* 右侧主编辑器区 */
.editor-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  background-color: #0b0f19;
  min-width: 0;
}

.editor-header-bar {
  height: 48px;
  background-color: #0f172a;
  border-bottom: 1px solid #1e293b;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
}

.rule-identity {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ver-tag {
  font-family: monospace;
}

.rule-title-display {
  font-size: 14px;
  font-weight: 600;
  color: #f8fafc;
}

.rule-key-display {
  font-family: Monaco, Consolas, monospace;
  font-size: 12px;
  color: #64748b;
}

.header-actions {
  display: flex;
  gap: 10px;
}

.btn-deploy {
  background-color: #0284c7;
  border-color: #0284c7;
  font-weight: 600;
}

.metadata-bar {
  background-color: #1e293b;
  border-bottom: 1px solid #334155;
  padding: 8px 16px;
  display: flex;
  align-items: center;
  gap: 16px;
}

.meta-field {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
}

.meta-field.flex-1 { flex: 1; }

.meta-label {
  color: #94a3b8;
  white-space: nowrap;
}

.meta-input {
  background-color: #0f172a;
  border: 1px solid #334155;
  color: #f1f5f9;
  border-radius: 4px;
  padding: 4px 8px;
  font-size: 12px;
  outline: none;
}

.meta-input.code {
  font-family: monospace;
  width: 140px;
}

.meta-select {
  background-color: #0f172a;
  border: 1px solid #334155;
  color: #f1f5f9;
  border-radius: 4px;
  padding: 4px 8px;
  font-size: 12px;
  outline: none;
}

/* 编辑器与沙箱上下分栏 */
.editor-split {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.code-editor-box {
  flex: 1;
  display: flex;
  flex-direction: column;
  background-color: #090d16;
  min-height: 0;
}

.editor-body {
  flex: 1;
  display: flex;
  overflow: hidden;
}

.gutter {
  width: 44px;
  background-color: #0f172a;
  color: #475569;
  padding: 14px 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  font-family: Monaco, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
  user-select: none;
  border-right: 1px solid #1e293b;
}

.code-area {
  flex: 1;
  background-color: transparent;
  color: #38bdf8;
  border: none;
  outline: none;
  padding: 14px;
  font-family: Monaco, Consolas, "Fira Code", monospace;
  font-size: 13px;
  line-height: 1.6;
  resize: none;
}

.editor-footer {
  height: 24px;
  background-color: #0f172a;
  border-top: 1px solid #1e293b;
  display: flex;
  align-items: center;
  padding: 0 16px;
  gap: 20px;
  font-family: monospace;
  font-size: 11px;
  color: #64748b;
}

.sync-status {
  margin-left: auto;
  color: #38bdf8;
}

/* 底部沙箱终端 */
.sandbox-terminal-box {
  height: 160px;
  background-color: #020617;
  border-top: 1px solid #1e293b;
  display: flex;
  flex-direction: column;
}

.terminal-bar {
  height: 36px;
  background-color: #0f172a;
  border-bottom: 1px solid #1e293b;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
  font-size: 12px;
  color: #94a3b8;
}

.term-left {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 500;
}

.btn-run {
  background-color: #d97706;
  border-color: #d97706;
  color: #ffffff;
}

.terminal-content {
  flex: 1;
  padding: 12px 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-family: Monaco, Consolas, monospace;
  font-size: 12px;
}

.input-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.prompt {
  color: #38bdf8;
  font-weight: 600;
}

.term-input {
  flex: 1;
  background-color: #0f172a;
  border: 1px solid #1e293b;
  color: #f1f5f9;
  border-radius: 4px;
  padding: 6px 10px;
  font-size: 12px;
  outline: none;
}

.trace-output {
  background-color: #090d16;
  border-left: 3px solid #10b981;
  padding: 8px 12px;
  border-radius: 4px;
}

.trace-output.fail {
  border-left-color: #ef4444;
}

.trace-line {
  color: #94a3b8;
  margin-bottom: 4px;
}

.t-tag { color: #38bdf8; }

.result-text {
  font-weight: bold;
  color: #f8fafc;
}
</style>
