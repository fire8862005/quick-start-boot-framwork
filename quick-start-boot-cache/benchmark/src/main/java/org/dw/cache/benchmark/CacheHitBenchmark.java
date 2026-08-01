package org.dw.cache.benchmark;

import java.util.Optional;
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

/** 同步、CompletionStage 和 Mono 完整公共入口的命中基准。 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class CacheHitBenchmark {

    @Benchmark
    public Optional<String> syncHit(GatewayState state) {
        return state.support.syncGet();
    }

    @Benchmark
    public Optional<String> asyncHit(GatewayState state) {
        return state.support.asyncGet().toCompletableFuture().join();
    }

    @Benchmark
    public String reactiveHit(GatewayState state) {
        // 基准必须消费 Mono 才能测量完整执行；生产响应式模块仍禁止阻塞。
        return state.support.reactiveGet().block();
    }

    @State(Scope.Benchmark)
    public static class GatewayState {

        @Param({ "local" })
        public String backend;

        @Param({ "127.0.0.1" })
        public String redisHost;

        @Param({ "6379" })
        public int redisPort;

        private CacheGatewayBenchmarkSupport support;

        @Setup
        public void setUp() {
            support = "redis".equals(backend) ? CacheGatewayBenchmarkSupport.redis(redisHost, redisPort)
                    : CacheGatewayBenchmarkSupport.local();
        }

        @TearDown
        public void tearDown() {
            support.close();
        }

    }

}
