package org.dw.reliablemessage.benchmark.load;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.opentest4j.TestAbortedException;
import org.testcontainers.containers.ContainerFetchException;
import org.testcontainers.DockerClientFactory;

/**
 * reliable-message benchmark 冒烟测试。
 */
class ReliableMessageBenchmarkSmokeTest {

    @ParameterizedTest(name = "provider={0}")
    @EnumSource(value = ReliableMessageBenchmarkProvider.class, names = { "KAFKA", "PULSAR", "RABBITMQ", "ROCKETMQ" })
    void shouldRunSmokeScenarioAndGenerateReports(ReliableMessageBenchmarkProvider provider) throws Exception {
        Assumptions.assumeTrue(DockerClientFactory.instance().isDockerAvailable(),
                "当前环境未提供 Docker，跳过 reliable-message benchmark smoke");

        ReliableMessageBenchmarkExecution execution;
        try {
            execution = new ReliableMessageBenchmarkScenarioRunner().run(
                    ReliableMessageBenchmarkScenario.smoke(provider),
                    Path.of("target", "benchmark-reports", provider.id()));
        }
        catch (ContainerFetchException exception) {
            throw new TestAbortedException("provider=" + provider.id() + " 镜像拉取失败，跳过 smoke: " + exception.getMessage(),
                    exception);
        }

        assertThat(execution.result().sentMessages()).isGreaterThan(0);
        assertThat(execution.result().handledMessages()).isGreaterThan(0);
        assertThat(execution.result().errorCount()).isEqualTo(0);
        assertThat(execution.reportFiles().markdownReport()).exists();
        assertThat(execution.reportFiles().jsonReport()).exists();
    }

}
