package org.dw.netty.core.handle.in;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.core.management.ConnectionAliasRegistry;
import org.dw.netty.core.management.ConnectionRegistrationService;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.extern.slf4j.Slf4j;

/**
 * 连接ID处理器。
 * <p>
 * 为每个新建立的连接分配一个全局唯一的真实连接ID，并将 ID 存储在通道属性中。
 * 当连接关闭时，会同步清理该连接下挂载的业务别名映射。
 *
 * @author praying
 * @date 2024/08/28
 */
@Slf4j
@Sharable
public class SimpleConnectionIdHandler extends ChannelInboundHandlerAdapter {

    /**
     * 连接ID前缀。
     */
    private static final String CONNECTION_ID_PREFIX = "conn";

    /**
     * 连接序号计数器。
     */
    private final AtomicLong connectionSequence = new AtomicLong(1);

    /**
     * 节点ID。
     */
    private final String nodeId;

    /**
     * 连接注册服务，可选。
     */
    private final ConnectionRegistrationService connectionRegistrationService;

    /**
     * 连接别名注册表，可选。
     */
    private final ConnectionAliasRegistry connectionAliasRegistry;

    /**
     * 运行时指标记录器，可选。
     */
    private final NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder;

    /**
     * 构造函数 - 完整版。
     *
     * @param nodeId 节点ID
     * @param connectionRegistrationService 连接注册服务
     * @param connectionAliasRegistry 连接别名注册表
     */
    public SimpleConnectionIdHandler(
            String nodeId,
            ConnectionRegistrationService connectionRegistrationService,
            ConnectionAliasRegistry connectionAliasRegistry,
            NettyRuntimeMetricsRecorder nettyRuntimeMetricsRecorder) {
        this.nodeId = nodeId != null ? nodeId : generateDefaultNodeId();
        this.connectionRegistrationService = connectionRegistrationService;
        this.connectionAliasRegistry = connectionAliasRegistry;
        this.nettyRuntimeMetricsRecorder = nettyRuntimeMetricsRecorder;
        log.info("初始化连接ID处理器，节点ID: {}", this.nodeId);
    }

    /**
     * 构造函数 - 带连接注册服务。
     *
     * @param nodeId 节点ID
     * @param connectionRegistrationService 连接注册服务
     */
    public SimpleConnectionIdHandler(String nodeId, ConnectionRegistrationService connectionRegistrationService) {
        this(nodeId, connectionRegistrationService, null, null);
    }

    /**
     * 构造函数 - 仅带别名注册表。
     *
     * @param nodeId 节点ID
     * @param connectionAliasRegistry 连接别名注册表
     */
    public SimpleConnectionIdHandler(String nodeId, ConnectionAliasRegistry connectionAliasRegistry) {
        this(nodeId, null, connectionAliasRegistry, null);
    }

    /**
     * 构造函数 - 简化版。
     *
     * @param nodeId 节点ID
     */
    public SimpleConnectionIdHandler(String nodeId) {
        this(nodeId, null, null, null);
    }

    /**
     * 构造函数 - 最简版。
     */
    public SimpleConnectionIdHandler() {
        this(null, null, null, null);
    }

    private String generateDefaultNodeId() {
        return "node-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        String connectionId = generateConnectionId();
        ctx.channel().attr(ChannelAttributes.CONNECTION_ID).set(connectionId);
        MdcUtils.withConnectionContext(ctx, () -> {
            if (nettyRuntimeMetricsRecorder != null) {
                nettyRuntimeMetricsRecorder.recordConnectionAccepted();
            }
            if (connectionRegistrationService != null) {
                connectionRegistrationService.registerConnection(connectionId, ctx.channel());
            }
            log.debug("【连接建立】: connectionId={}, 远程地址={}, Pipeline={} ",
                    connectionId,
                    ctx.channel().remoteAddress(),
                    ctx.pipeline().names());
        });
        ctx.fireChannelActive();
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        MdcUtils.withConnectionContext(ctx, () -> ctx.fireChannelRead(msg));
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        MdcUtils.withConnectionContext(ctx, () -> {
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            if (nettyRuntimeMetricsRecorder != null) {
                nettyRuntimeMetricsRecorder.recordConnectionClosed();
            }
            if (connectionId != null && connectionAliasRegistry != null) {
                connectionAliasRegistry.unbindAll(connectionId);
            }
            if (connectionRegistrationService != null && connectionId != null) {
                connectionRegistrationService.unregisterConnection(connectionId);
            }
            log.debug("【连接断开】: connectionId={}, 远程地址={}, Pipeline={}",
                    connectionId,
                    ctx.channel().remoteAddress(),
                    ctx.pipeline().names());
        });
        ctx.channel().attr(ChannelAttributes.TRACE_ID).set(null);
        ctx.fireChannelInactive();
    }

    private String generateConnectionId() {
        long sequence = connectionSequence.getAndIncrement();
        String randomSuffix = UUID.randomUUID().toString().substring(0, 8);
        return String.format("%s-%s-%d-%s", CONNECTION_ID_PREFIX, nodeId, sequence, randomSuffix);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        MdcUtils.withConnectionContext(ctx, () -> {
            log.error("【连接异常】: 连接ID处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }

    /**
     * 获取当前节点ID。
     *
     * @return 节点ID
     */
    public String getNodeId() {
        return nodeId;
    }
}
