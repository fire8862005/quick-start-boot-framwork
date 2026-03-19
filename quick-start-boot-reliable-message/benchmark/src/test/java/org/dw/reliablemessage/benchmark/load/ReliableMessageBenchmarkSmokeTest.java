package org.dw.reliablemessage.benchmark.load;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;

/**
 * reliable-message benchmark 冒烟测试。
 */
class ReliableMessageBenchmarkSmokeTest {

    @Test
    void shouldRunSmokeScenarioAndGenerateReports() throws Exception {
        Assumptions.assumeTrue(DockerClientFactory.instance().isDockerAvailable(), "当前环境未提供 Docker，跳过 reliable-message benchmark smoke");

        ReliableMessageBenchmarkExecution execution = new ReliableMessageBenchmarkScenarioRunner().run(
                ReliableMessageBenchmarkScenario.smoke(),
                Path.of("target", "benchmark-reports"));

        assertThat(execution.result().sentMessages()).isGreaterThan(0);
        assertThat(execution.result().handledMessages()).isGreaterThan(0);
        assertThat(execution.result().errorCount()).isEqualTo(0);
        assertThat(execution.reportFiles().markdownReport()).exists();
        assertThat(execution.reportFiles().jsonReport()).exists();
    }
}
