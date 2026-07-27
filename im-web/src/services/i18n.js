import { ref } from 'vue';

const locale = ref(localStorage.getItem('im_locale') || 'zh');

const translations = {
  zh: {
    logo_title: 'Ginger IM',
    logo_subtitle: '分布式即时通讯系统',
    login_tab: '账号登录',
    register_tab: '新用户注册',
    input_user_id: '账号 ID',
    placeholder_user_id: '请输入账号ID...',
    input_username: '用户昵称',
    placeholder_username: '请输入用户昵称...',
    input_password: '登录密码',
    placeholder_password: '请输入密码...',
    input_avatar: '选择个性头像',
    remember_me_label: '自动登录 / 记住密码',
    btn_login: '登录',
    btn_register: '立即注册',
    btn_waiting: '请稍候...',
    err_server_conn: '连接服务器失败，请确保 IM 服务端已启动在 9003 端口！',
    
    sidebar_online: '在线',
    sidebar_logout: '退出',
    tab_friends: '联系人',
    tab_groups: '群组',
    action_add_friend: '添加',
    placeholder_add_friend: '输入好友账号并回车...',
    action_create_group: '+ 新建群聊',
    empty_friends: '暂无好友，在上方输入好友ID添加',
    empty_groups: '暂无群聊，点击上方按钮新建',
    
    header_members: '成员数',
    header_members_unit: '人',
    btn_play_voice: '语音播放',
    tool_emoji: '😀 表情',
    tool_voice_hold: '🎙️ 按住说话',
    tool_voice_release: '🎙️ 松开发送...',
    placeholder_chat_input: '输入消息，Enter 键发送...',
    btn_send: '发送',
    
    placeholder_title: '进入 Ginger Distributed IM',
    placeholder_desc: '在左侧选择好友或群组开始聊天',
    
    modal_title: '新建群聊',
    modal_group_id: '群组 ID',
    placeholder_group_id: '请输入群组ID...',
    modal_group_name: '群组名称',
    placeholder_group_name: '请输入群组名称...',
    modal_members: '选择成员',
    btn_cancel: '取消',
    btn_confirm: '确认创建',
    empty_select_friends: '暂无好友，请先添加好友',
    
    alert_add_self: '无法添加自己为好友！',
    alert_register_success: '注册账号成功，请使用该账号登录！',
    alert_register_fail: '注册失败: ',
    alert_mic_permission: '请授予麦克风权限以录制语音消息！'
  },
  en: {
    logo_title: 'Ginger IM',
    logo_subtitle: 'Distributed Instant Messaging System',
    login_tab: 'Sign In',
    register_tab: 'Sign Up',
    input_user_id: 'User ID',
    placeholder_user_id: 'Enter your User ID...',
    input_username: 'Nickname',
    placeholder_username: 'Enter your nickname...',
    input_password: 'Password',
    placeholder_password: 'Enter your password...',
    input_avatar: 'Choose Avatar',
    remember_me_label: 'Remember Me / Auto Login',
    btn_login: 'Login',
    btn_register: 'Register',
    btn_waiting: 'Please wait...',
    err_server_conn: 'Failed to connect. Please ensure the IM server is running on port 9003!',
    
    sidebar_online: 'Online',
    sidebar_logout: 'Logout',
    tab_friends: 'Contacts',
    tab_groups: 'Groups',
    action_add_friend: 'Add',
    placeholder_add_friend: 'Enter contact ID...',
    action_create_group: '+ New Group',
    empty_friends: 'No contacts. Enter contact ID above to add.',
    empty_groups: 'No groups. Click the button above to create one.',
    
    header_members: 'Members',
    header_members_unit: '',
    btn_play_voice: 'Play Voice',
    tool_emoji: '😀 Emoji',
    tool_voice_hold: '🎙️ Hold to Speak',
    tool_voice_release: '🎙️ Release to Send...',
    placeholder_chat_input: 'Type a message, press Enter to send...',
    btn_send: 'Send',
    
    placeholder_title: 'Welcome to Ginger Distributed IM',
    placeholder_desc: 'Select a contact or group on the left to start chatting',
    
    modal_title: 'Create Group',
    modal_group_id: 'Group ID',
    placeholder_group_id: 'Enter Group ID...',
    modal_group_name: 'Group Name',
    placeholder_group_name: 'Enter Group Name...',
    modal_members: 'Select Members',
    btn_cancel: 'Cancel',
    btn_confirm: 'Create',
    empty_select_friends: 'No contacts. Please add contacts first.',
    
    alert_add_self: 'You cannot add yourself as a friend!',
    alert_register_success: 'Registration successful! Please login.',
    alert_register_fail: 'Registration failed: ',
    alert_mic_permission: 'Please grant microphone permissions to record voice messages!'
  }
};

export const i18n = {
  locale,
  t: (key) => {
    return translations[locale.value][key] || key;
  },
  setLocale: (lang) => {
    if (translations[lang]) {
      locale.value = lang;
      localStorage.setItem('im_locale', lang);
    }
  }
};

export default i18n;
