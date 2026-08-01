package org.dw.cache.benchmark;

import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.CommandLineOptions;

/** QuickCache JMH 命令行入口。 */
public final class CacheBenchmarkMain {

    private CacheBenchmarkMain() {
    }

    public static void main(String[] args) throws Exception {
        new Runner(new CommandLineOptions(args)).run();
    }

}
