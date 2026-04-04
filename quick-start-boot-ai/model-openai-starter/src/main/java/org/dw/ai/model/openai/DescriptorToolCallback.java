package org.dw.ai.model.openai;

import org.dw.ai.api.model.AgentToolDescriptor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * 只暴露工具定义给模型，不在模型层执行工具。
 */
final class DescriptorToolCallback implements ToolCallback {

    private final ToolDefinition toolDefinition;

    private final ToolMetadata toolMetadata;

    DescriptorToolCallback(AgentToolDescriptor descriptor) {
        this.toolDefinition = ToolDefinition.builder()
                .name(descriptor.name())
                .description(descriptor.description())
                .inputSchema(descriptor.inputSchema())
                .build();
        this.toolMetadata = ToolMetadata.builder()
                .returnDirect(descriptor.returnDirect())
                .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return this.toolDefinition;
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return this.toolMetadata;
    }

    @Override
    public String call(String toolInput) {
        throw new UnsupportedOperationException("DescriptorToolCallback 不直接执行工具");
    }

}
