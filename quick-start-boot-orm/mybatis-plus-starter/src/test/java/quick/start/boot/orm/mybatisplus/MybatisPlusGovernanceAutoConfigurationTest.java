package quick.start.boot.orm.mybatisplus;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import quick.start.boot.orm.governance.config.PersistenceGovernanceAutoConfiguration;
import quick.start.boot.orm.governance.error.PersistenceErrorDescriptorResolver;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link MybatisPlusGovernanceAutoConfiguration} 测试。
 */
class MybatisPlusGovernanceAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner().withConfiguration(
            AutoConfigurations.of(PersistenceGovernanceAutoConfiguration.class, MybatisPlusGovernanceAutoConfiguration.class));

    @Test
    void shouldRegisterMybatisPlusGovernanceBeans() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(MybatisPlusInterceptor.class);
            assertThat(context).hasSingleBean(MetaObjectHandler.class);
            assertThat(context).hasSingleBean(PersistenceErrorDescriptorResolver.class);
        });
    }

}
