package org.ginger.im.server;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.apache.curator.test.TestingServer;
import org.ginger.im.common.codec.IMPacketDecoder;
import org.ginger.im.common.codec.IMPacketEncoder;
import org.ginger.im.common.model.ChatMessage;
import org.ginger.im.common.model.LoginRequest;
import org.ginger.im.common.protocol.Packet;
import org.ginger.im.server.session.RedisSessionRouter;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.*;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 分布式 IM 系统集群端到端集成测试
 *
 * @author ginger
 */
public class DistributedIMIntegrationTest {

    private TestingServer zkTestServer;
    private IMServerApp server1;
    private IMServerApp server2;
    
    private int imPort1;
    private int rpcPort1;
    private int imPort2;
    private int rpcPort2;

    private EventLoopGroup clientGroup;
    private Channel clientAChannel;
    private Channel clientBChannel;

    private final LinkedBlockingQueue<ChatMessage> clientBReceivedMessages = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<org.ginger.im.common.model.AddFriendResponse> clientBReceivedFriends = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<org.ginger.im.common.model.CreateGroupResponse> clientBGroupCreated = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<org.ginger.im.common.model.GroupChatMessage> clientBReceivedGroupMessages = new LinkedBlockingQueue<>();
    private final Map<String, String> mockRedisMap = new ConcurrentHashMap<>();

    private redis.clients.jedis.Jedis mockJedis;
    private final Map<String, java.util.Set<String>> mockRedisSets = new ConcurrentHashMap<>();

    @Before
    public void setUp() throws Exception {
        mockRedisMap.clear();
        mockRedisSets.clear();
        // 1. 启动内嵌 ZooKeeper，提供服务发现支持 (使用空闲随机端口)
        zkTestServer = new TestingServer();
        org.ginger.registry.zk.util.CuratorUtils.setZookeeperAddress(zkTestServer.getConnectString());

        // 2. 模拟 Redis (Jedis)
        JedisPool mockPool = mock(JedisPool.class);
        this.mockJedis = mock(Jedis.class, invocation -> {
            String methodName = invocation.getMethod().getName();
            Object[] args = invocation.getArguments();
            switch (methodName) {
                case "set": {
                    String key = (String) args[0];
                    String val = (String) args[1];
                    mockRedisMap.put(key, val);
                    return "OK";
                }
                case "get": {
                    String key = (String) args[0];
                    return mockRedisMap.get(key);
                }
                case "del": {
                    String key = (String) args[0];
                    mockRedisMap.remove(key);
                    return 1L;
                }
                case "sadd": {
                    String key = (String) args[0];
                    java.util.Set<String> s = mockRedisSets.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet());
                    for (int i = 1; i < args.length; i++) {
                        Object arg = args[i];
                        if (arg != null && arg.getClass().isArray()) {
                            int len = java.lang.reflect.Array.getLength(arg);
                            for (int j = 0; j < len; j++) {
                                Object val = java.lang.reflect.Array.get(arg, j);
                                if (val != null) {
                                    s.add(val.toString());
                                }
                            }
                        } else if (arg != null) {
                            s.add(arg.toString());
                        }
                    }
                    return 1L;
                }
                case "smembers": {
                    String key = (String) args[0];
                    java.util.Set<String> s = mockRedisSets.get(key);
                    return s == null ? new java.util.HashSet<>() : new java.util.HashSet<>(s);
                }
                case "close": {
                    return null;
                }
                default: {
                    return Mockito.RETURNS_DEFAULTS.answer(invocation);
                }
            }
        });
        when(mockPool.getResource()).thenReturn(mockJedis);

        // 注入模拟的 JedisPool 到 RedisSessionRouter 中
        Field poolField = RedisSessionRouter.class.getDeclaredField("jedisPool");
        poolField.setAccessible(true);
        poolField.set(null, mockPool);

        // 3. 动态分配闲置端口
        int wsPort1;
        int wsPort2;
        try (java.net.ServerSocket s1 = new java.net.ServerSocket(0);
             java.net.ServerSocket s2 = new java.net.ServerSocket(0);
             java.net.ServerSocket s3 = new java.net.ServerSocket(0);
             java.net.ServerSocket s4 = new java.net.ServerSocket(0);
             java.net.ServerSocket s5 = new java.net.ServerSocket(0);
             java.net.ServerSocket s6 = new java.net.ServerSocket(0)) {
            imPort1 = s1.getLocalPort();
            rpcPort1 = s2.getLocalPort();
            wsPort1 = s3.getLocalPort();
            imPort2 = s4.getLocalPort();
            rpcPort2 = s5.getLocalPort();
            wsPort2 = s6.getLocalPort();
        }

        // 4. 启动 IM 节点集群（节点 1 与 节点 2）
        server1 = new IMServerApp("127.0.0.1", imPort1, rpcPort1, wsPort1);
        server2 = new IMServerApp("127.0.0.1", imPort2, rpcPort2, wsPort2);

        server1.start("127.0.0.1", 6379);
        server2.start("127.0.0.1", 6379);

        // 等待服务节点注册完毕
        Thread.sleep(1500);

        // 5. 连接客户端 A 到 服务端 1
        clientGroup = new NioEventLoopGroup();
        
        Bootstrap bA = new Bootstrap()
                .group(clientGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(new IMPacketDecoder());
                        ch.pipeline().addLast(new IMPacketEncoder());
                        ch.pipeline().addLast(new SimpleChannelInboundHandler<Packet>() {
                            @Override
                            protected void channelRead0(ChannelHandlerContext ctx, Packet msg) {}
                        });
                    }
                });
        clientAChannel = bA.connect("127.0.0.1", imPort1).sync().channel();

        // 6. 连接客户端 B 到 服务端 2
        Bootstrap bB = new Bootstrap()
                .group(clientGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(new IMPacketDecoder());
                        ch.pipeline().addLast(new IMPacketEncoder());
                        ch.pipeline().addLast(new SimpleChannelInboundHandler<Packet>() {
                            @Override
                            protected void channelRead0(ChannelHandlerContext ctx, Packet msg) {
                                if (msg instanceof ChatMessage) {
                                    clientBReceivedMessages.add((ChatMessage) msg);
                                } else if (msg instanceof org.ginger.im.common.model.AddFriendResponse) {
                                    clientBReceivedFriends.add((org.ginger.im.common.model.AddFriendResponse) msg);
                                } else if (msg instanceof org.ginger.im.common.model.CreateGroupResponse) {
                                    clientBGroupCreated.add((org.ginger.im.common.model.CreateGroupResponse) msg);
                                } else if (msg instanceof org.ginger.im.common.model.GroupChatMessage) {
                                    clientBReceivedGroupMessages.add((org.ginger.im.common.model.GroupChatMessage) msg);
                                }
                            }
                        });
                    }
                });
        clientBChannel = bB.connect("127.0.0.1", imPort2).sync().channel();

        // 7. 登录上线注册 Session 会话
        LoginRequest loginA = LoginRequest.builder().userId("UserA").username("UserA").build();
        loginA.setSerializerCode((byte) 2); // 使用 Kryo
        clientAChannel.writeAndFlush(loginA);

        LoginRequest loginB = LoginRequest.builder().userId("UserB").username("UserB").build();
        loginB.setSerializerCode((byte) 2); // 使用 Kryo
        clientBChannel.writeAndFlush(loginB);

        // 等待会话完成绑定
        Thread.sleep(1000);
    }

    @After
    public void tearDown() throws Exception {
        if (clientAChannel != null) clientAChannel.close();
        if (clientBChannel != null) clientBChannel.close();
        if (clientGroup != null) clientGroup.shutdownGracefully();
        if (server1 != null) server1.stop();
        if (server2 != null) server2.stop();
        if (zkTestServer != null) zkTestServer.stop();
        mockRedisMap.clear();
    }

    @Test
    public void testDistributedMessageRouting() throws Exception {
        // UserA 在 Server1，UserB 在 Server2
        // 验证全局路由状态注册
        Assert.assertEquals("127.0.0.1:" + rpcPort1, mockRedisMap.get("im:session:UserA"));
        Assert.assertEquals("127.0.0.1:" + rpcPort2, mockRedisMap.get("im:session:UserB"));

        // UserA 发送消息给 UserB，期望触发跨机 RPC 转发并最终到达 UserB 的 Socket 连接
        ChatMessage chatMsg = ChatMessage.builder()
                .fromUserId("UserA")
                .toUserId("UserB")
                .message("Hello UserB, this is a cross-server distributed message!")
                .build();
        chatMsg.setSerializerCode((byte) 2);

        clientAChannel.writeAndFlush(chatMsg);

        // 从客户端 B 的接收阻塞队列里弹出来，最长等待 5 秒
        ChatMessage received = clientBReceivedMessages.poll(5, TimeUnit.SECONDS);

        Assert.assertNotNull("ChatMessage was not received by Client B!", received);
        Assert.assertEquals("UserA", received.getFromUserId());
        Assert.assertEquals("UserB", received.getToUserId());
        Assert.assertEquals("Hello UserB, this is a cross-server distributed message!", received.getMessage());

        // 验证添加好友事件 (UserA 发起添加 UserB，期待 B 实时感知其好友列表变更)
        org.ginger.im.common.model.AddFriendRequest addFriend = org.ginger.im.common.model.AddFriendRequest.builder()
                .userId("UserA")
                .friendId("UserB")
                .build();
        addFriend.setSerializerCode((byte) 2);
        clientAChannel.writeAndFlush(addFriend);

        org.ginger.im.common.model.AddFriendResponse friendResp = clientBReceivedFriends.poll(5, TimeUnit.SECONDS);
        Assert.assertNotNull("AddFriendResponse not received by Client B!", friendResp);
        Assert.assertTrue(friendResp.isSuccess());
        Assert.assertEquals("UserA", friendResp.getFriendId());
        Assert.assertTrue(friendResp.getFriends().contains("UserA"));

        // 验证群聊创建事件
        org.ginger.im.common.model.CreateGroupRequest createGroup = org.ginger.im.common.model.CreateGroupRequest.builder()
                .groupId("Group_1")
                .groupName("TestGroup")
                .memberIds(java.util.Arrays.asList("UserA", "UserB"))
                .build();
        createGroup.setSerializerCode((byte) 2);
        clientAChannel.writeAndFlush(createGroup);

        org.ginger.im.common.model.CreateGroupResponse groupResp = clientBGroupCreated.poll(5, TimeUnit.SECONDS);
        Assert.assertNotNull("CreateGroupResponse not received by Client B!", groupResp);
        Assert.assertTrue(groupResp.isSuccess());
        Assert.assertEquals("Group_1", groupResp.getGroupId());
        System.out.println("DEBUG: mockRedisSets -> " + mockRedisSets);
        System.out.println("DEBUG: getGroupMembers Group_1 -> " + org.ginger.im.server.session.RedisSessionRouter.getGroupMembers("Group_1"));
        Assert.assertTrue(groupResp.getMemberIds().contains("UserB"));

        // 验证分布式群聊消息转发事件
        org.ginger.im.common.model.GroupChatMessage groupMsg = org.ginger.im.common.model.GroupChatMessage.builder()
                .fromUserId("UserA")
                .toGroupId("Group_1")
                .message("Hello Group Members!")
                .msgType(0)
                .build();
        groupMsg.setSerializerCode((byte) 2);
        clientAChannel.writeAndFlush(groupMsg);

        org.ginger.im.common.model.GroupChatMessage receivedGroupMsg = clientBReceivedGroupMessages.poll(5, TimeUnit.SECONDS);
        Assert.assertNotNull("GroupChatMessage not received by Client B!", receivedGroupMsg);
        Assert.assertEquals("UserA", receivedGroupMsg.getFromUserId());
        Assert.assertEquals("Group_1", receivedGroupMsg.getToGroupId());
        Assert.assertEquals("Hello Group Members!", receivedGroupMsg.getMessage());
    }
}
