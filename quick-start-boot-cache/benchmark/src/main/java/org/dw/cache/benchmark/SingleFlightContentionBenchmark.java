package org.dw.cache.benchmark;

import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

/** 高并发同键未命中的实际回源次数和运行中映射清理基准。 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 2, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class SingleFlightContentionBenchmark {

    @Benchmark
    public SingleFlightBenchmarkSupport.Result sameKeyWave(ContentionState state) {
        return state.support.runWave();
    }

    @State(Scope.Benchmark)
    public static class ContentionState {

        @Param({ "32" })
        public int concurrency;

        private SingleFlightBenchmarkSupport support;

        @Setup
        public void setUp() {
            support = new SingleFlightBenchmarkSupport(concurrency);
        }

        @TearDown
        public void tearDown() {
            support.close();
        }

    }

}
