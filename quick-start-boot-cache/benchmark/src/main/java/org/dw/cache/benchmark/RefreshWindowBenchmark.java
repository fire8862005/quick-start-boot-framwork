package org.dw.cache.benchmark;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.dw.cache.store.caffeine.CaffeineRefreshWindow;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/** 高基数逻辑过期刷新窗口的吞吐和有界容量基准。 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 2, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class RefreshWindowBenchmark {

    private static final int OPERATIONS = 10_000;

    @Benchmark
    @OperationsPerInvocation(OPERATIONS)
    public long highCardinality(WindowState state) {
        for (int index = 0; index < OPERATIONS; index++) {
            state.window.tryOpen("refresh-" + index, Duration.ofMinutes(1));
        }
        state.window.cleanUp();
        return state.window.estimatedSize();
    }

    @State(Scope.Thread)
    public static class WindowState {

        @Param({ "1000" })
        public long maximumSize;

        private CaffeineRefreshWindow window;

        @Setup(Level.Invocation)
        public void setUp() {
            window = new CaffeineRefreshWindow(maximumSize);
        }

    }

}
