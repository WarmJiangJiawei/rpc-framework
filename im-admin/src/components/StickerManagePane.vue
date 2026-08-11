<template>
  <div class="sticker-manage-container">
    <!-- 顶部状态与资产概览指挥栏 -->
    <div class="metrics-banner">
      <div class="metric-card">
        <div class="metric-icon pack-icon">
          <el-icon :size="20"><FolderOpened /></el-icon>
        </div>
        <div class="metric-info">
          <div class="metric-label">表情包专辑总量</div>
          <div class="metric-value">{{ packList.length }} <span class="unit-tag">套专辑</span></div>
        </div>
      </div>

      <div class="metric-divider"></div>

      <div class="metric-card">
        <div class="metric-icon global-icon">
          <el-icon :size="20"><Check /></el-icon>
        </div>
        <div class="metric-info">
          <div class="metric-label">全员通用表情包</div>
          <div class="metric-value text-success">{{ globalPacksCount }} <span class="unit-tag">全员可发</span></div>
        </div>
      </div>

      <div class="metric-divider"></div>

      <div class="metric-card">
        <div class="metric-icon custom-icon">
          <el-icon :size="20"><User /></el-icon>
        </div>
        <div class="metric-info">
          <div class="metric-label">特定用户专属贴纸包</div>
          <div class="metric-value text-primary">{{ customPacksCount }} <span class="unit-tag">精细化授权</span></div>
        </div>
      </div>

      <div class="metric-divider"></div>

      <div class="metric-card">
        <div class="metric-icon minio-icon">
          <el-icon :size="20"><Picture /></el-icon>
        </div>
        <div class="metric-info">
          <div class="metric-label">MinIO 媒体存储节点</div>
          <div class="metric-value text-warning">ONLINE <span class="unit-tag">直联只读加速</span></div>
        </div>
      </div>
    </div>

    <!-- 主工作区：左侧专辑列表 + 右侧表情图库管理格栅 -->
    <div class="sticker-workspace">
      <!-- 左侧：表情包专辑面板 -->
      <div class="pack-sidebar">
        <div class="aside-header">
          <span class="aside-title">表情包专辑列表</span>
          <el-button type="primary" size="small" @click="showCreatePackModal = true">
            <el-icon><Plus /></el-icon> 新建专辑
          </el-button>
        </div>

        <div class="pack-list">
          <div 
            v-for="pack in packList" 
            :key="pack.id" 
            class="pack-item-card"
            :class="{ active: selectedPack.id === pack.id }"
            @click="selectPack(pack)"
          >
            <img :src="pack.coverUrl || defaultCover" class="pack-cover" alt="pack cover" />
            <div class="pack-info">
              <div class="pack-name-row">
                <span class="pack-name">{{ pack.packName }}</span>
                <el-tag :type="pack.packType === 0 ? 'success' : 'warning'" size="small">
                  {{ pack.packType === 0 ? '全员通用' : '专属授权' }}
                </el-tag>
              </div>
              <div class="pack-key-row">
                <code>{{ pack.packKey }}</code>
                <span class="count-tag">{{ pack.items ? pack.items.length : 0 }} 图</span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- 右侧：选中表情包下的表情贴纸网格与操作中台 -->
      <div class="items-main-panel">
        <div class="main-header">
          <div class="active-pack-title">
            <img :src="selectedPack.coverUrl || defaultCover" class="header-cover" alt="cover" />
            <div class="title-details">
              <h3>{{ selectedPack.packName || '未选择专辑' }} <span class="key-sub">({{ selectedPack.packKey }})</span></h3>
              <p>
                类型: <strong>{{ selectedPack.packType === 0 ? '全员默认可用' : '特定指定用户可用' }}</strong>
                <span v-if="selectedPack.packType === 1" class="assigned-users-summary">
                  | 已授权用户: {{ selectedPack.assignedUserIds ? selectedPack.assignedUserIds.join(', ') : '无' }}
                </span>
              </p>
            </div>
          </div>

          <div class="header-actions">
            <el-button v-if="selectedPack.packType === 1" type="warning" plain size="small" @click="openAssignUsersModal">
              <el-icon><User /></el-icon> 专属用户授权
            </el-button>
            <el-button type="primary" size="small" @click="showAddItemModal = true">
              <el-icon><Upload /></el-icon> 上传添加表情图片
            </el-button>
          </div>
        </div>

        <!-- 表情贴纸画廊网格 -->
        <div class="sticker-grid-container">
          <div v-if="!selectedPack.items || selectedPack.items.length === 0" class="empty-holder">
            <el-empty description="当前表情包专辑内暂无表情贴纸，请点击【上传添加表情图片】" />
          </div>

          <div v-else class="sticker-gallery">
            <div v-for="item in selectedPack.items" :key="item.id" class="sticker-grid-item">
              <div class="img-wrapper">
                <img :src="item.imgUrl" :alt="item.title" class="sticker-img" />
              </div>
              <div class="item-footer">
                <span class="item-title">{{ item.title || '表情' }}</span>
                <el-button type="danger" link size="small" icon="Delete" @click="deleteItem(item.id)">
                  删除
                </el-button>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 新建表情包 Dialog -->
    <el-dialog v-model="showCreatePackModal" title="➕ 新建表情包专辑" width="500px">
      <el-form :model="createPackForm" label-width="110px">
        <el-form-item label="专辑 Key" required>
          <el-input v-model="createPackForm.packKey" placeholder="例如: doge_pack (英文)" />
        </el-form-item>
        <el-form-item label="专辑名称" required>
          <el-input v-model="createPackForm.packName" placeholder="例如: 阿柴萌趣通用表情包" />
        </el-form-item>
        <el-form-item label="封面图片 URL">
          <el-input v-model="createPackForm.coverUrl" placeholder="MinIO 链接或图片地址" />
        </el-form-item>
        <el-form-item label="共享范围" required>
          <el-radio-group v-model="createPackForm.packType">
            <el-radio :label="0">全员通用 (所有注册用户可发)</el-radio>
            <el-radio :label="1">特定用户专属 (需要指定授权账号)</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showCreatePackModal = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitCreatePack">创建专辑</el-button>
      </template>
    </el-dialog>

    <!-- 上传/添加表情贴纸 Dialog -->
    <el-dialog v-model="showAddItemModal" title="📷 添加表情贴纸至专辑" width="500px">
      <el-form :model="addItemForm" label-width="110px">
        <el-form-item label="表情名称">
          <el-input v-model="addItemForm.title" placeholder="例如: 吃瓜狗头" />
        </el-form-item>
        <el-form-item label="图片直连地址" required>
          <el-input v-model="addItemForm.imgUrl" placeholder="输入 MinIO 图片直链 URL 或图片网络链接" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showAddItemModal = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitAddItem">添加表情</el-button>
      </template>
    </el-dialog>

    <!-- 专属用户授权 Dialog -->
    <el-dialog v-model="showAssignUsersModal" title="👤 专属表情包授权管理" width="540px">
      <div style="margin-bottom: 12px; font-size: 13px; color: #64748b;">
        请输入允许使用专辑 <strong>[{{ selectedPack.packName }}]</strong> 的 IM 用户 ID 列表 (多个以逗号隔开)：
      </div>
      <el-input 
        v-model="assignUserIdsInput" 
        type="textarea" 
        :rows="3" 
        placeholder="例如: user01, user02, user03" 
      />
      <template #footer>
        <el-button @click="showAssignUsersModal = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitAssignUsers">保存授权更新</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { 
  FolderOpened, Check, User, Picture, Plus, Upload
} from '@element-plus/icons-vue';
import api from '../services/adminApi';

const defaultCover = 'https://api.dicebear.com/7.x/bottts/svg?seed=sticker';

const packList = ref([]);
const selectedPack = reactive({
  id: null,
  packKey: '',
  packName: '',
  coverUrl: '',
  packType: 0,
  items: [],
  assignedUserIds: []
});

const submitLoading = ref(false);
const showCreatePackModal = ref(false);
const showAddItemModal = ref(false);
const showAssignUsersModal = ref(false);

const createPackForm = reactive({
  packKey: '',
  packName: '',
  coverUrl: '',
  packType: 0
});

const addItemForm = reactive({
  title: '',
  imgUrl: ''
});

const assignUserIdsInput = ref('');

const globalPacksCount = computed(() => packList.value.filter(p => p.packType === 0).length);
const customPacksCount = computed(() => packList.value.filter(p => p.packType === 1).length);

const selectPack = (pack) => {
  selectedPack.id = pack.id;
  selectedPack.packKey = pack.packKey;
  selectedPack.packName = pack.packName;
  selectedPack.coverUrl = pack.coverUrl;
  selectedPack.packType = pack.packType;
  selectedPack.items = pack.items || [];
  selectedPack.assignedUserIds = pack.assignedUserIds || [];
};

const fetchPackList = async () => {
  try {
    const res = await api.get('/api/admin/sticker/pack/list');
    if (res.data.success && res.data.packs) {
      packList.value = res.data.packs;
      if (packList.value.length > 0) {
        const found = packList.value.find(p => p.id === selectedPack.id) || packList.value[0];
        selectPack(found);
      }
    }
  } catch (e) {
    ElMessage.error('获取表情包列表失败');
  }
};

const submitCreatePack = async () => {
  if (!createPackForm.packKey || !createPackForm.packName) {
    ElMessage.warning('专辑 Key 与名称不能为空');
    return;
  }
  submitLoading.value = true;
  try {
    const res = await api.post('/api/admin/sticker/pack/create', createPackForm);
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showCreatePackModal.value = false;
      fetchPackList();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    submitLoading.value = false;
    ElMessage.error('创建专辑失败');
  }
};

const submitAddItem = async () => {
  if (!selectedPack.id) {
    ElMessage.warning('请先选择表情包专辑');
    return;
  }
  if (!addItemForm.imgUrl) {
    ElMessage.warning('表情图片直链地址不能为空');
    return;
  }
  submitLoading.value = true;
  try {
    const res = await api.post('/api/admin/sticker/item/add', {
      packId: selectedPack.id,
      title: addItemForm.title,
      imgUrl: addItemForm.imgUrl
    });
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showAddItemModal.value = false;
      addItemForm.title = '';
      addItemForm.imgUrl = '';
      fetchPackList();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    submitLoading.value = false;
    ElMessage.error('添加表情失败');
  }
};

const deleteItem = async (itemId) => {
  try {
    await ElMessageBox.confirm('确定要删除此表情图片吗？', '确认删除', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    });
    const res = await api.post(`/api/admin/sticker/item/delete?itemId=${itemId}`);
    if (res.data.success) {
      ElMessage.success(res.data.message);
      fetchPackList();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {}
};

const openAssignUsersModal = () => {
  assignUserIdsInput.value = selectedPack.assignedUserIds ? selectedPack.assignedUserIds.join(', ') : '';
  showAssignUsersModal.value = true;
};

const submitAssignUsers = async () => {
  submitLoading.value = true;
  try {
    const userIds = assignUserIdsInput.value
      .split(/[,，\n]/)
      .map(s => s.trim())
      .filter(s => s.length > 0);

    const res = await api.post('/api/admin/sticker/pack/assign-users', {
      packId: selectedPack.id,
      userIds: userIds
    });
    submitLoading.value = false;
    if (res.data.success) {
      ElMessage.success(res.data.message);
      showAssignUsersModal.value = false;
      fetchPackList();
    } else {
      ElMessage.error(res.data.message);
    }
  } catch (e) {
    submitLoading.value = false;
    ElMessage.error('更新授权失败');
  }
};

onMounted(() => {
  fetchPackList();
});
</script>

<style scoped>
.sticker-manage-container {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 110px);
  gap: 16px;
  background-color: #f8fafc;
  padding: 12px;
  border-radius: 10px;
}

.metrics-banner {
  display: flex;
  align-items: center;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 16px 24px;
}

.metric-card {
  display: flex;
  align-items: center;
  gap: 14px;
  flex: 1;
}

.metric-icon {
  width: 42px;
  height: 42px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.pack-icon { background-color: #eff6ff; color: #3b82f6; }
.global-icon { background-color: #ecfdf5; color: #10b981; }
.custom-icon { background-color: #fef3c7; color: #d97706; }
.minio-icon { background-color: #f5f3ff; color: #8b5cf6; }

.metric-info {
  display: flex;
  flex-direction: column;
}

.metric-label {
  font-size: 12px;
  color: #64748b;
  font-weight: 500;
}

.metric-value {
  font-size: 18px;
  font-weight: 700;
  color: #0f172a;
  margin-top: 2px;
}

.text-success { color: #10b981; }
.text-primary { color: #3b82f6; }
.text-warning { color: #d97706; }

.unit-tag {
  font-size: 12px;
  font-weight: normal;
  color: #64748b;
}

.metric-divider {
  width: 1px;
  height: 36px;
  background-color: #f1f5f9;
  margin: 0 20px;
}

.sticker-workspace {
  display: flex;
  flex: 1;
  gap: 16px;
  min-height: 0;
}

.pack-sidebar {
  width: 320px;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.aside-header {
  height: 48px;
  padding: 0 16px;
  border-bottom: 1px solid #f1f5f9;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #fafafa;
}

.aside-title {
  font-size: 13px;
  font-weight: 600;
  color: #0f172a;
}

.pack-list {
  flex: 1;
  overflow-y: auto;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.pack-item-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px;
  background-color: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.pack-item-card:hover {
  border-color: #cbd5e1;
  background-color: #f8fafc;
}

.pack-item-card.active {
  border-color: #3b82f6;
  background-color: #eff6ff;
}

.pack-cover {
  width: 44px;
  height: 44px;
  border-radius: 6px;
  object-fit: cover;
  background-color: #f1f5f9;
}

.pack-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.pack-name-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.pack-name {
  font-size: 13px;
  font-weight: 600;
  color: #0f172a;
}

.pack-key-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  color: #64748b;
}

.pack-key-row code {
  font-family: monospace;
}

.count-tag {
  background-color: #e2e8f0;
  padding: 1px 6px;
  border-radius: 10px;
}

.items-main-panel {
  flex: 1;
  background: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.main-header {
  height: 64px;
  padding: 0 20px;
  border-bottom: 1px solid #f1f5f9;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #ffffff;
}

.active-pack-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-cover {
  width: 42px;
  height: 42px;
  border-radius: 6px;
  object-fit: cover;
}

.title-details h3 {
  margin: 0;
  font-size: 15px;
  color: #0f172a;
}

.key-sub {
  font-family: monospace;
  font-size: 12px;
  color: #64748b;
  font-weight: normal;
}

.title-details p {
  margin: 2px 0 0 0;
  font-size: 12px;
  color: #64748b;
}

.assigned-users-summary {
  color: #d97706;
  font-weight: 500;
}

.header-actions {
  display: flex;
  gap: 10px;
}

.sticker-grid-container {
  flex: 1;
  padding: 20px;
  overflow-y: auto;
}

.empty-holder {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
}

.sticker-gallery {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(130px, 1fr));
  gap: 16px;
}

.sticker-grid-item {
  background-color: #ffffff;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  transition: all 0.2s ease;
}

.sticker-grid-item:hover {
  border-color: #3b82f6;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
}

.img-wrapper {
  width: 90px;
  height: 90px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.sticker-img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
}

.item-footer {
  margin-top: 8px;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.item-title {
  font-size: 12px;
  color: #475569;
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
