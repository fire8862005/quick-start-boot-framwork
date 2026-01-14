package org.dw.netty.core.handle.in;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.netty.common.constant.ChannelAttributes;
import org.dw.netty.common.support.MdcUtils;
import org.dw.netty.core.management.DistributedConnectionManager;

import io.netty.channel.ChannelHandler.Sharable;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import lombok.extern.slf4j.Slf4j;

/**
 * 连接ID处理器
 * <p>
 * 为每个新建立的连接分配一个全局唯一的连接ID，并将ID存储在通道属性中。
 * 支持分布式部署环境，生成的ID包含节点标识，确保在多节点环境中的唯一性。
 * 可选择性地将连接注册到分布式连接管理器中，实现跨节点的连接管理。
 * <p>
 * 连接ID的格式为: PREFIX-NODE_ID-SEQUENCE_NUMBER-RANDOM_SUFFIX
 *
 * @author praying
 * @date 2024/08/28
 */
@Slf4j
@Sharable
public class SimpleConnectionIdHandler extends ChannelInboundHandlerAdapter {

    /**
     * 连接ID前缀
     */
    private static final String CONNECTION_ID_PREFIX = "conn";
    
    /**
     * 连接序号计数器，用于生成递增序号
     */
    private final AtomicLong connectionSequence = new AtomicLong(1);
    
    /**
     * 节点ID，用于在分布式环境中标识当前节点
     */
    private final String nodeId;
    
    /**
     * 分布式连接管理器，可选
     */
    private final DistributedConnectionManager connectionManager;

    /**
     * 构造函数 - 完整版，支持分布式连接管理
     *
     * @param nodeId 节点ID
     * @param connectionManager 连接管理器
     */
    public SimpleConnectionIdHandler(String nodeId, DistributedConnectionManager connectionManager) {
        this.nodeId = nodeId != null ? nodeId : generateDefaultNodeId();
        this.connectionManager = connectionManager;
        log.info("初始化增强型连接ID处理器，节点ID: {}", this.nodeId);
    }
    
    /**
     * 构造函数 - 简化版，仅使用节点ID
     *
     * @param nodeId 节点ID
     */
    public SimpleConnectionIdHandler(String nodeId) {
        this(nodeId, null);
    }
    
    /**
     * 构造函数 - 最简版，自动生成节点ID
     */
    public SimpleConnectionIdHandler() {
        this(null, null);
    }
    
    /**
     * 生成默认节点ID
     * 
     * @return 默认节点ID
     */
    private String generateDefaultNodeId() {
        return "node-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * 当通道激活（连接建立）时被调用
     * <p>
     * 生成唯一连接ID并存储在通道属性中
     *
     * @param ctx 通道处理上下文
     */
    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        // 生成包含节点标识的唯一连接ID
        String connectionId = generateConnectionId();
        
        // 将连接ID存储在通道属性中
        ctx.channel().attr(ChannelAttributes.CONNECTION_ID).set(connectionId);
        MdcUtils.withConnectionContext(ctx, () -> {
            // 如果配置了连接管理器，则注册连接
            if (connectionManager != null) {
                connectionManager.registerConnection(connectionId, ctx.channel());
            }
            log.debug("【连接建立】: 远程地址={}, Pipeline: {}",
                    ctx.channel().remoteAddress(),
                    ctx.pipeline().names());
        });
        // 继续处理管道中的下一个处理器
        ctx.fireChannelActive();
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        // 即使为 null（极端情况），也继续执行
        MdcUtils.withConnectionContext(ctx, () -> {
            // ← 下游所有 handler 自动继承 MDC
            ctx.fireChannelRead(msg);
        });
    }

    /**
     * 当通道非活动（连接关闭）时被调用
     *
     * @param ctx 通道处理上下文
     */
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        MdcUtils.withConnectionContext(ctx, () -> {
            // 获取连接ID
            String connectionId = ctx.channel().attr(ChannelAttributes.CONNECTION_ID).get();
            // 如果配置了连接管理器，则注销连接
            if (connectionManager != null && connectionId != null) {
                connectionManager.unregisterConnection(connectionId);
            }
            log.debug("【连接断开】: 远程地址={}, Pipeline: {}",
                    ctx.channel().remoteAddress(),
                    ctx.pipeline().names());
        });
        ctx.channel().attr(ChannelAttributes.TRACE_ID).set(null);
        // 继续处理管道中的下一个处理器
        ctx.fireChannelInactive();
    }

    /**
     * 生成唯一连接ID
     * <p>
     * 使用前缀+节点ID+序号+随机后缀的格式，确保在分布式环境中的唯一性
     *
     * @return 唯一连接ID
     */
    private String generateConnectionId() {
        long sequence = connectionSequence.getAndIncrement();
        String randomSuffix = UUID.randomUUID().toString().substring(0, 8);
        return String.format("%s-%s-%d-%s", CONNECTION_ID_PREFIX, nodeId, sequence, randomSuffix);
    }

    /**
     * 处理器异常处理
     *
     * @param ctx 通道处理上下文
     * @param cause 异常原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        MdcUtils.withConnectionContext(ctx, () -> {
            log.error("【连接异常】: 连接ID处理器异常: {}", cause.getMessage(), cause);
        });
        ctx.fireExceptionCaught(cause);
    }
    
    /**
     * 获取当前节点ID
     * 
     * @return 节点ID
     */
    public String getNodeId() {
        return nodeId;
    }
} 