import { ref } from 'vue';
import { toast } from './toast';

class IMClientService {
  constructor() {
    this.socket = null;
    this.isLoggedIn = ref(false);
    this.myUserId = ref('');
    this.myUsername = ref('');
    this.myAvatar = ref('🐱');
    this.loading = ref(false);
    this.errorMessage = ref('');
    this.friends = ref(new Set());
    this.friendProfilesMap = ref({}); // 存储好友ID -> { username, avatar }
    this.groups = ref([]);
    this.allMessages = ref({});
    this.unreadCount = ref({});
    this.listeners = [];
  }

  // 这里的 connect 方法内部执行 HTTP POST 登录
  async connect(userId, password) {
    this.loading.value = true;
    this.errorMessage.value = '';
    this.myUserId.value = userId;

    try {
      const response = await fetch('http://127.0.0.1:8080/api/login', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({ userId, password })
      });

      const data = await response.json();
      this.loading.value = false;

      if (data.success) {
        // 保存用户认证凭证到 localStorage，实现页面刷新自动重连
        localStorage.setItem('im_userId', userId);
        localStorage.setItem('im_password', password);

        this.isLoggedIn.value = true;
        this.myUsername.value = data.username || userId;
        this.myAvatar.value = data.avatar || '🐱';
        
        if (data.friends) {
          this.friends.value = new Set(data.friends);
        }
        if (data.friendProfiles) {
          const map = {};
          data.friendProfiles.forEach(p => {
            map[p.userId] = p;
          });
          this.friendProfilesMap.value = map;
        }
        if (data.groups) {
          this.groups.value = data.groups.map(g => ({
            id: g.groupId,
            name: g.groupName,
            members: g.memberIds
          }));
        }

        // 2. 账号密码 HTTP 登录成功后，建立 WebSocket 并发送握手包进行 Netty 端的 Session 映射
        this.connectWebSocket(userId);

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
    this.socket = new WebSocket('ws://127.0.0.1:9003/ws');

    this.socket.onopen = () => {
      console.log('[IM-Client] WebSocket connected. Binding session...');
      // LOGIN_REQUEST 此时仅用作 Netty 网关内存 Session 绑定与 ZK 服务发现地址广播
      const loginRequest = {
        command: 1, 
        userId: userId,
        username: userId,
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
    this.loading.value = true;
    this.errorMessage.value = '';

    try {
      const response = await fetch('http://127.0.0.1:8080/api/register', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({ userId, username, password, avatar })
      });

      const data = await response.json();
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

  handleIncomingPacket(packet) {
    const cmd = packet.command;
    switch (cmd) {
      case 2: // LOGIN_RESPONSE
        console.log('[IM-Client] Session bound successfully via WebSocket', packet.message);
        break;

      case 13: // FRIEND_STATUS_NOTIFICATION
        console.log('[IM-Client] Friend status changed', packet.userId, packet.online);
        if (this.friendProfilesMap.value[packet.userId]) {
          this.friendProfilesMap.value[packet.userId].online = packet.online;
        }
        break;

      case 3: // CHAT_MESSAGE
        this.appendMessage('single', packet.fromUserId === this.myUserId.value ? packet.toUserId : packet.fromUserId, packet);
        if (packet.fromUserId !== this.myUserId.value && !this.friendProfilesMap.value[packet.fromUserId]) {
          this.friendProfilesMap.value[packet.fromUserId] = {
            userId: packet.fromUserId,
            username: packet.fromUserId,
            avatar: '👤'
          };
          this.friends.value.add(packet.fromUserId);
        }
        break;

      case 5: // ADD_FRIEND_RESPONSE
        if (packet.success) {
          if (packet.message === 'incoming_friend_request') {
            const applicant = packet.friendId;
            const agree = confirm(`用户【${applicant}】请求添加您为好友，是否同意？`);
            if (agree) {
              this.addFriend(applicant);
            }
          } else if (packet.message === 'friend_request_sent') {
            toast.info('好友申请已发送，等待对方通过。');
          } else if (packet.message === 'approved') {
            const friendId = packet.friendId;
            this.friends.value.add(friendId);
            fetch(`http://127.0.0.1:8080/api/user/profile?userId=${friendId}`)
              .then(res => res.json())
              .then(data => {
                if (data.success) {
                  this.friendProfilesMap.value[friendId] = data;
                } else {
                  this.friendProfilesMap.value[friendId] = {
                    userId: friendId,
                    username: friendId,
                    avatar: '👤'
                  };
                }
              })
              .catch(() => {
                this.friendProfilesMap.value[friendId] = {
                  userId: friendId,
                  username: friendId,
                  avatar: '👤'
                };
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
    const packet = {
      command: 3, // CHAT_MESSAGE
      fromUserId: this.myUserId.value,
      toUserId: toUserId,
      message: content,
      msgType: msgType,
      serializerCode: 1
    };
    this.socket.send(JSON.stringify(packet));
    this.appendMessage('single', toUserId, packet);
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
    const request = {
      command: 4, // ADD_FRIEND_REQUEST
      userId: this.myUserId.value,
      friendId: friendId,
      serializerCode: 1
    };
    this.socket.send(JSON.stringify(request));
  }

  async deleteFriend(friendId) {
    try {
      const res = await fetch(`http://127.0.0.1:8080/api/user/deleteFriend?userId=${this.myUserId.value}&friendId=${friendId}`, {
        method: 'POST'
      });
      const data = await res.json();
      if (data.success) {
        this.friends.value.delete(friendId);
        return true;
      }
      return false;
    } catch (err) {
      console.error('Failed to delete friend', err);
      return false;
    }
  }

  createGroup(groupId, groupName, memberIds) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) return;
    const request = {
      command: 6, // CREATE_GROUP_REQUEST
      groupId: groupId,
      groupName: groupName,
      memberIds: memberIds,
      serializerCode: 1
    };
    this.socket.send(JSON.stringify(request));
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
    const userId = localStorage.getItem('im_userId');
    const password = localStorage.getItem('im_password');
    if (userId && password) {
      console.log('[IM-Client] Found cached credentials, auto-connecting for user:', userId);
      await this.connect(userId, password);
      return true;
    }
    return false;
  }

  disconnect() {
    if (this.socket) {
      this.socket.close();
      this.socket = null;
    }
    // 退出登录时，清除本地缓存凭证
    localStorage.removeItem('im_userId');
    localStorage.removeItem('im_password');

    this.isLoggedIn.value = false;
    this.friends.value = new Set();
    this.friendProfilesMap.value = {};
    this.groups.value = [];
    this.allMessages.value = {};
    this.unreadCount.value = {};
  }
}

export const imClient = new IMClientService();
export default imClient;
