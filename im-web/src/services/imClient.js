import { ref } from 'vue';
import { toast } from './toast';
import api from './api.js';

class IMClientService {
  constructor() {
    this.socket = null;
    this.isLoggedIn = ref(false);
    this.myUserId = ref('');
    this.myUsername = ref('');
    this.myAvatar = ref('🐱');
    this.mySignature = ref('');
    this.loading = ref(false);
    this.errorMessage = ref('');
    this.friends = ref(new Set());
    this.friendProfilesMap = ref({}); // 存储好友ID -> { username, avatar }
    this.pendingRequests = ref([]); // 存储待处理的好友申请 profile 列表
    this.groups = ref([]);
    this.allMessages = ref({});
    this.unreadCount = ref({});
    this.listeners = [];
  }

  // 这里的 connect 方法内部执行 HTTP POST 登录
  async connect(userId, password, rememberMe = false) {
    const normUserId = userId.trim().toLowerCase();
    this.loading.value = true;
    this.errorMessage.value = '';
    this.myUserId.value = normUserId;

    try {
      const response = await api.post('/api/login', { userId: normUserId, password });
      const data = response.data;
      this.loading.value = false;

      if (data.success) {
        // 根据是否勾选"自动登录"，将凭证保存在 localStorage 或 sessionStorage 中
        if (rememberMe) {
          localStorage.setItem('im_userId', normUserId);
          localStorage.setItem('im_password', password);
          localStorage.setItem('im_remember_me', 'true');
          sessionStorage.removeItem('im_userId');
          sessionStorage.removeItem('im_password');
        } else {
          sessionStorage.setItem('im_userId', normUserId);
          sessionStorage.setItem('im_password', password);
          localStorage.removeItem('im_userId');
          localStorage.removeItem('im_password');
          localStorage.removeItem('im_remember_me');
        }

        this.isLoggedIn.value = true;
        this.myUsername.value = data.username || normUserId;
        this.myAvatar.value = data.avatar || '🐱';
        this.mySignature.value = data.signature || '';
        
        if (data.friends) {
          this.friends.value = new Set(data.friends.map(f => f.trim().toLowerCase()));
        }
        if (data.friendProfiles) {
          const map = {};
          data.friendProfiles.forEach(p => {
            if (p.userId) {
              map[p.userId.trim().toLowerCase()] = p;
            }
          });
          this.friendProfilesMap.value = map;
        }
        if (data.pendingRequests) {
          this.pendingRequests.value = data.pendingRequests;
        }
        if (data.groups) {
          this.groups.value = data.groups.map(g => ({
            id: g.groupId,
            name: g.groupName,
            groupId: g.groupId,
            groupName: g.groupName,
            avatar: g.avatar,
            ownerId: g.ownerId,
            announcement: g.announcement,
            members: g.memberIds || (g.members || []).map(m => typeof m === 'object' ? m.userId : m)
          }));
        }
        if (data.unreadCounts) {
          const uCount = {};
          for (const [senderId, count] of Object.entries(data.unreadCounts)) {
            uCount[`single:${senderId.trim().toLowerCase()}`] = count;
          }
          this.unreadCount.value = uCount;
        }

        // 2. 账号密码 HTTP 登录成功后，建立 WebSocket 并发送握手包进行 Netty 端的 Session 映射
        this.connectWebSocket(normUserId);

      } else {
        this.errorMessage.value = data.message;
      }
    } catch (err) {
      console.error('[IM-Client] HTTP REST Login failed', err);
      this.errorMessage.value = '连接服务器失败，请确保 IM 服务端已启动！';
      this.loading.value = false;
    }
  }

  // 建立 WebSocket 长连接通道，绑定长连接通道状态
  connectWebSocket(userId) {
    const normUserId = userId.trim().toLowerCase();
    this.socket = new WebSocket('ws://127.0.0.1:9003/ws');

    this.socket.onopen = () => {
      console.log('[IM-Client] WebSocket connected. Binding session...');
      // LOGIN_REQUEST 此时仅用作 Netty 网关内存 Session 绑定与 ZK 服务发现地址广播
      const loginRequest = {
        command: 1, 
        userId: normUserId,
        username: normUserId,
        password: '', // HTTP 已验密，此处传递空字串触发服务端快速通道绑定
        serializerCode: 1
      };
      this.socket.send(JSON.stringify(loginRequest));
    };

    this.socket.onmessage = (event) => {
      try {
        const packet = JSON.parse(event.data);
        this.handleIncomingPacket(packet);
      } catch (e) {
        console.error('[IM-Client] Failed to parse WebSocket message', e);
      }
    };

    this.socket.onerror = (err) => {
      console.error('[IM-Client] WebSocket connection error', err);
    };

    this.socket.onclose = () => {
      console.log('[IM-Client] WebSocket connection closed');
      this.isLoggedIn.value = false;
    };
  }

  // 账号注册改为标准 HTTP POST REST API 请求
  async register(userId, username, password, avatar) {
    const normUserId = userId.trim().toLowerCase();
    this.loading.value = true;
    this.errorMessage.value = '';

    try {
      const response = await api.post('/api/register', { userId: normUserId, username, password, avatar });
      const data = response.data;
      this.loading.value = false;

      // 通知 LoginPanel 进行注册结果展示回调
      this.notifyListeners('register', data);
    } catch (err) {
      console.error('[IM-Client] HTTP REST Register failed', err);
      this.errorMessage.value = '注册请求发送失败，请确保服务端正常启动！';
      this.loading.value = false;
      this.notifyListeners('register', { success: false, message: '注册失败，请检查网络！' });
    }
  }

  // 统一的 Reactivity 安全更新好友 Profiles 映射方法，强制触发 Vue3 界面刷新
  updateProfileInMap(friendId, updates) {
    if (!friendId) return;
    const normFriendId = friendId.trim().toLowerCase();
    const currentProfile = this.friendProfilesMap.value[normFriendId] || {
      userId: normFriendId,
      username: normFriendId,
      avatar: '👤'
    };
    this.friendProfilesMap.value = {
      ...this.friendProfilesMap.value,
      [normFriendId]: {
        ...currentProfile,
        ...updates
      }
    };
  }

  handleIncomingPacket(packet) {
    const cmd = packet.command;
    switch (cmd) {
      case 2: // LOGIN_RESPONSE
        console.log('[IM-Client] Session bound successfully via WebSocket', packet.message);
        break;

      case 13: // FRIEND_STATUS_NOTIFICATION
        console.log('[IM-Client] Friend status changed', packet.userId, packet.online);
        this.updateProfileInMap(packet.userId, { online: packet.online });
        break;

      case 14: // KICKOUT_NOTIFICATION
        console.warn('[IM-Client] Kickout notification received:', packet.reason);
        toast.error(packet.reason || '您的账号已在其他设备登录，您已被迫下线！');
        this.disconnect();
        break;

      case 3: // CHAT_MESSAGE
        this.appendMessage('single', packet.fromUserId === this.myUserId.value ? packet.toUserId : packet.fromUserId, packet);
        const normFromUser = packet.fromUserId.trim().toLowerCase();
        if (normFromUser !== this.myUserId.value && !this.friendProfilesMap.value[normFromUser]) {
          this.updateProfileInMap(normFromUser, {
            userId: normFromUser,
            username: normFromUser,
            avatar: '👤'
          });
          this.friends.value.add(normFromUser);
        }
        break;

      case 5: // ADD_FRIEND_RESPONSE
        if (packet.success) {
          if (packet.message === 'incoming_friend_request') {
            const applicant = packet.friendId;
            api.get(`/api/user/profile?userId=${applicant}&currentUserId=${this.myUserId.value}`)
              .then(res => {
                const data = res.data;
                if (data.success) {
                  const exists = this.pendingRequests.value.some(r => r.userId.toLowerCase() === applicant.toLowerCase());
                  if (!exists) {
                    this.pendingRequests.value = [data, ...this.pendingRequests.value];
                  }
                  toast.info(`收到来自【${data.username || data.userId}】的好友申请！`);
                }
              })
              .catch(() => {
                const exists = this.pendingRequests.value.some(r => r.userId.toLowerCase() === applicant.toLowerCase());
                if (!exists) {
                  this.pendingRequests.value = [{
                    userId: applicant,
                    username: applicant,
                    avatar: '👤'
                  }, ...this.pendingRequests.value];
                }
                toast.info(`收到来自【${applicant}】的好友申请！`);
              });
          } else if (packet.message === 'friend_request_sent') {
            toast.info('好友申请已发送，等待对方通过。');
          } else if (packet.message === 'approved') {
            const friendId = packet.friendId;
            const normFriendId = friendId.trim().toLowerCase();
            this.friends.value.add(normFriendId);
            this.pendingRequests.value = this.pendingRequests.value.filter(r => r.userId.toLowerCase() !== normFriendId);
            api.get(`/api/user/profile?userId=${normFriendId}&currentUserId=${this.myUserId.value}`)
              .then(res => {
                const data = res.data;
                if (data.success) {
                  this.updateProfileInMap(normFriendId, data);
                } else {
                  this.updateProfileInMap(normFriendId, {
                    userId: normFriendId,
                    username: normFriendId,
                    avatar: '👤'
                  });
                }
              })
              .catch(() => {
                this.updateProfileInMap(normFriendId, {
                  userId: normFriendId,
                  username: normFriendId,
                  avatar: '👤'
                });
              });
            toast.success(`您与【${friendId}】已成功建立好友关系！`);
          }
        } else {
          toast.error(packet.message);
        }
        this.notifyListeners('addFriend', packet);
        break;

      case 7: // CREATE_GROUP_RESPONSE
        if (packet.success) {
          if (!this.groups.value.some(g => g.id === packet.groupId)) {
            this.groups.value.push({
              id: packet.groupId,
              name: packet.groupName,
              members: packet.memberIds
            });
          }
        }
        this.notifyListeners('createGroup', packet);
        break;

      case 8: // GROUP_CHAT_MESSAGE
        this.appendMessage('group', packet.toGroupId, packet);
        break;

      case 10: // HISTORY_RESPONSE
        this.handleHistoryResponse(packet);
        break;
    }
  }

  handleHistoryResponse(packet) {
    const key = `${packet.chatType === 0 ? 'single' : 'group'}:${packet.targetId}`;
    const mappedMessages = (packet.messages || []).map(m => {
      if (packet.chatType === 0) {
        return {
          command: 3,
          fromUserId: m.fromUserId,
          toUserId: m.toId,
          message: m.message,
          msgType: m.msgType
        };
      } else {
        return {
          command: 8,
          fromUserId: m.fromUserId,
          toGroupId: m.toId,
          message: m.message,
          msgType: m.msgType
        };
      }
    });

    this.allMessages.value[key] = mappedMessages;
    this.notifyListeners('historyLoaded', { key, messages: mappedMessages });
  }

  appendMessage(type, sessionId, message) {
    const key = `${type}:${sessionId}`;
    if (!this.allMessages.value[key]) {
      this.allMessages.value[key] = [];
    }
    this.allMessages.value[key].push(message);
    this.notifyListeners('message', { type, sessionId, message });
  }

  sendPrivateMessage(toUserId, content, msgType) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) return;
    const normToUserId = toUserId.trim().toLowerCase();
    const packet = {
      command: 3, // CHAT_MESSAGE
      fromUserId: this.myUserId.value,
      toUserId: normToUserId,
      message: content,
      msgType: msgType,
      serializerCode: 1
    };
    this.socket.send(JSON.stringify(packet));
    this.appendMessage('single', normToUserId, packet);
  }

  sendGroupMessage(toGroupId, content, msgType) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) return;
    const packet = {
      command: 8, // GROUP_CHAT_MESSAGE
      fromUserId: this.myUserId.value,
      toGroupId: toGroupId,
      message: content,
      msgType: msgType,
      serializerCode: 1
    };
    this.socket.send(JSON.stringify(packet));
    this.appendMessage('group', toGroupId, packet);
  }

  sendHistoryRequest(targetId, chatType) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) return;
    const request = {
      command: 9, // HISTORY_REQUEST
      userId: this.myUserId.value,
      targetId: targetId,
      chatType: chatType,
      serializerCode: 1
    };
    this.socket.send(JSON.stringify(request));
    console.log('[IM-Client] Sent history request for target:', targetId, 'type:', chatType);
  }

  addFriend(friendId) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) return;
    const normFriendId = friendId.trim().toLowerCase();
    const request = {
      command: 4, // ADD_FRIEND_REQUEST
      userId: this.myUserId.value,
      friendId: normFriendId,
      serializerCode: 1
    };
    this.socket.send(JSON.stringify(request));
  }

  async deleteFriend(friendId) {
    const normFriendId = friendId.trim().toLowerCase();
    try {
      const res = await api.post(`/api/user/deleteFriend?userId=${this.myUserId.value}&friendId=${normFriendId}`);
      const data = res.data;
      if (data.success) {
        this.friends.value.delete(normFriendId);
        const newMap = { ...this.friendProfilesMap.value };
        delete newMap[normFriendId];
        this.friendProfilesMap.value = newMap;
        return true;
      }
      return false;
    } catch (err) {
      console.error('Failed to delete friend', err);
      return false;
    }
  }

  async createGroup(groupName, memberIds = []) {
    try {
      const payload = {
        ownerId: this.myUserId.value,
        groupName: groupName || '',
        initialMembers: memberIds
      };
      const res = await api.post('/api/business/group/create', payload);
      const data = res.data;
      if (data.success) {
        const newGroup = {
          id: data.groupId,
          name: data.groupName,
          groupId: data.groupId,
          groupName: data.groupName,
          avatar: data.avatar,
          ownerId: data.ownerId,
          announcement: data.announcement,
          members: (data.members || []).map(m => typeof m === 'object' ? m.userId : m)
        };
        const existsIdx = this.groups.value.findIndex(g => g.id === data.groupId || g.groupId === data.groupId);
        if (existsIdx >= 0) {
          this.groups.value[existsIdx] = newGroup;
        } else {
          this.groups.value.push(newGroup);
        }
        this.notifyListeners('createGroup', data);
        toast.success(`群聊【${data.groupName}】创建成功！`);
        return data;
      } else {
        toast.error(data.message || '建群失败');
        return null;
      }
    } catch (err) {
      console.error('[IM-Client] Failed to create group', err);
      toast.error('创建群组失败，请稍后重试');
      return null;
    }
  }

  async fetchMyGroups() {
    if (!this.myUserId.value) return;
    try {
      const res = await api.get(`/api/business/group/my-groups?userId=${encodeURIComponent(this.myUserId.value)}`);
      const data = res.data;
      if (data.success && data.groups) {
        this.groups.value = data.groups.map(g => ({
          id: g.groupId,
          name: g.groupName,
          groupId: g.groupId,
          groupName: g.groupName,
          avatar: g.avatar,
          ownerId: g.ownerId,
          announcement: g.announcement,
          members: g.memberIds || (g.members || []).map(m => typeof m === 'object' ? m.userId : m)
        }));
        // 自动并发补全各个群聊的成员详情
        for (const grp of this.groups.value) {
          if (!grp.members || grp.members.length === 0) {
            this.fetchGroupDetail(grp.id);
          }
        }
      }
    } catch (err) {
      console.error('[IM-Client] Failed to fetch user groups', err);
    }
  }

  async fetchGroupDetail(groupId) {
    if (!groupId) return null;
    try {
      const res = await api.get(`/api/business/group/detail?groupId=${encodeURIComponent(groupId)}`);
      const data = res.data;
      if (data.success) {
        const memberIds = (data.members || []).map(m => typeof m === 'object' ? m.userId : m);
        const updatedGroup = {
          id: data.groupId,
          name: data.groupName,
          groupId: data.groupId,
          groupName: data.groupName,
          avatar: data.avatar,
          ownerId: data.ownerId,
          announcement: data.announcement,
          members: memberIds,
          memberDetails: data.members
        };
        const idx = this.groups.value.findIndex(g => g.id === groupId || g.groupId === groupId);
        if (idx >= 0) {
          this.groups.value[idx] = { ...this.groups.value[idx], ...updatedGroup };
        } else {
          this.groups.value.push(updatedGroup);
        }
        return updatedGroup;
      }
    } catch (err) {
      console.error('[IM-Client] Failed to fetch group detail', err);
    }
    return null;
  }

  async addMembersToGroup(groupId, memberIds) {
    try {
      const url = `/api/business/group/add-members?groupId=${encodeURIComponent(groupId)}&operatorId=${encodeURIComponent(this.myUserId.value)}`;
      const res = await api.post(url, memberIds);
      const data = res.data;
      if (data.success) {
        toast.success('已将好友拉入群聊');
        await this.fetchMyGroups();
        return true;
      } else {
        toast.error(data.message || '拉人入群失败');
        return false;
      }
    } catch (err) {
      console.error('Failed to add group members', err);
      return false;
    }
  }

  async leaveGroup(groupId) {
    try {
      const url = `/api/business/group/leave?groupId=${encodeURIComponent(groupId)}&userId=${encodeURIComponent(this.myUserId.value)}`;
      const res = await api.post(url);
      const data = res.data;
      if (data.success) {
        toast.success('已退出群聊');
        this.groups.value = this.groups.value.filter(g => g.id !== groupId);
        return true;
      } else {
        toast.error(data.message || '退出群聊失败');
        return false;
      }
    } catch (err) {
      console.error('Failed to leave group', err);
      return false;
    }
  }

  registerListener(listener) {
    this.listeners.push(listener);
  }

  unregisterListener(listener) {
    this.listeners = this.listeners.filter(l => l !== listener);
  }

  notifyListeners(event, data) {
    for (const listener of this.listeners) {
      if (typeof listener[event] === 'function') {
        listener[event](data);
      }
    }
  }

  // 页面加载或刷新时，尝试读取本地缓存凭证执行自动登录重连
  async tryAutoLogin() {
    // 1. 优先从 sessionStorage 读取（代表活跃的标签页会话刷新）
    let userId = sessionStorage.getItem('im_userId');
    let password = sessionStorage.getItem('im_password');
    let rememberMe = false;

    // 2. 若无，则尝试从 localStorage 读取（代表勾选了自动登录的长期会话）
    if (!userId || !password) {
      userId = localStorage.getItem('im_userId');
      password = localStorage.getItem('im_password');
      rememberMe = localStorage.getItem('im_remember_me') === 'true';
    }

    if (userId && password) {
      console.log('[IM-Client] Found cached credentials, auto-connecting for user:', userId);
      await this.connect(userId, password, rememberMe);
      return true;
    }
    return false;
  }

  disconnect() {
    if (this.socket) {
      this.socket.close();
      this.socket = null;
    }
    // 退出登录时，清除本地缓存凭证及会话凭证
    localStorage.removeItem('im_userId');
    localStorage.removeItem('im_password');
    localStorage.removeItem('im_remember_me');
    sessionStorage.removeItem('im_userId');
    sessionStorage.removeItem('im_password');

    this.isLoggedIn.value = false;
    this.friends.value = new Set();
    this.friendProfilesMap.value = {};
    this.pendingRequests.value = [];
    this.groups.value = [];
    this.allMessages.value = {};
    this.unreadCount.value = {};
    this.mySignature.value = '';
  }

  // 修改个人资料 (包含签名、头像、昵称)
  async updateProfile(username, avatar, signature) {
    this.loading.value = true;
    try {
      const response = await api.post('/api/user/update', {
        userId: this.myUserId.value,
        username,
        avatar,
        signature
      });
      const data = response.data;
      this.loading.value = false;
      if (data.success) {
        this.myUsername.value = username;
        this.myAvatar.value = avatar;
        this.mySignature.value = signature;
        toast.success('个人信息更新成功！');
        return true;
      } else {
        toast.error(data.message || '更新失败，请重试');
        return false;
      }
    } catch (err) {
      console.error('[IM-Client] Update profile failed', err);
      this.loading.value = false;
      toast.error('网络连接失败，请确保服务端正常运行');
      return false;
    }
  }

  // 修改好友备注
  async updateFriendRemark(friendId, remark) {
    const normFriendId = friendId.trim().toLowerCase();
    this.loading.value = true;
    try {
      const response = await api.post('/api/user/updateRemark', {
        userId: this.myUserId.value,
        friendId: normFriendId,
        remark
      });
      const data = response.data;
      this.loading.value = false;
      if (data.success) {
        this.updateProfileInMap(normFriendId, { remark });
        toast.success('备注修改成功！');
        return true;
      } else {
        toast.error(data.message || '修改备注失败');
        return false;
      }
    } catch (err) {
      console.error('[IM-Client] Update remark failed', err);
      this.loading.value = false;
      toast.error('网络连接失败，请确保服务端正常运行');
      return false;
    }
  }
}

export const imClient = new IMClientService();
export default imClient;
