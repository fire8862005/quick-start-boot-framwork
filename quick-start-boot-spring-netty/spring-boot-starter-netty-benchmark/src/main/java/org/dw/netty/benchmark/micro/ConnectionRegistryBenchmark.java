package org.dw.netty.benchmark.micro;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.dw.netty.core.management.InMemoryConnectionAliasRegistry;
import org.dw.netty.core.management.LocalConnectionDirectory;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Threads;

/**
 * 本地连接目录与别名注册表微基准。
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
public class ConnectionRegistryBenchmark {

    private InMemoryConnectionAliasRegistry aliasRegistry;

    private LocalConnectionDirectory connectionDirectory;

    private AtomicLong sequence = new AtomicLong(1);

    @Setup
    public void setup() {
        aliasRegistry = new InMemoryConnectionAliasRegistry();
        connectionDirectory = new LocalConnectionDirectory("node-bench");
    }

    @Benchmark
    @Threads(8)
    public String bindResolveAlias() {
        long current = sequence.getAndIncrement();
        String alias = "user-" + current;
        String connectionId = "conn-" + current;
        aliasRegistry.bindAlias("user", alias, connectionId);
        return aliasRegistry.resolveConnectionId("user", alias);
    }

    @Benchmark
    @Threads(8)
    public String registerLookupConnection() {
        long current = sequence.getAndIncrement();
        String connectionId = "conn-" + current;
        connectionDirectory.registerConnection(connectionId, "node-bench",
                "127.0.0.1:" + ThreadLocalRandom.current().nextInt(10_000, 60_000));
        return connectionDirectory.getNodeId(connectionId);
    }

}
