package org.dw.netty.benchmark.load;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAdder;

import org.dw.netty.benchmark.BenchmarkMode;
import org.dw.netty.benchmark.BenchmarkProtocol;
import org.dw.netty.benchmark.BenchmarkScenario;

/**
 * 基于 Socket 的轻量压测客户端。
 * <p>
 * 该实现以“单机核心链路可重复验证”为目标，优先保证易运行和结果稳定， 不追求客户端本身的极限性能。
 */
public final class SocketLoadClient {

    private SocketLoadClient() {
    }

    public static ClientRunStats run(BenchmarkScenario scenario, String host, int port, int durationSeconds)
            throws Exception {
        ExecutorService executorService = Executors.newFixedThreadPool(scenario.connectionCount());
        List<Future<ClientRunStats>> futures = new ArrayList<>();
        for (int index = 0; index < scenario.connectionCount(); index++) {
            futures.add(executorService.submit(new ClientWorker(scenario, host, port, durationSeconds)));
        }

        LongAdder sentMessages = new LongAdder();
        LongAdder completedMessages = new LongAdder();
        LongAdder errorCount = new LongAdder();
        try {
            for (Future<ClientRunStats> future : futures) {
                ClientRunStats stats = future.get();
                sentMessages.add(stats.sentMessages());
                completedMessages.add(stats.completedMessages());
                errorCount.add(stats.errorCount());
            }
        }
        finally {
            executorService.shutdownNow();
            executorService.awaitTermination(10, TimeUnit.SECONDS);
        }
        return new ClientRunStats(sentMessages.longValue(), completedMessages.longValue(), errorCount.longValue());
    }

    private static final class ClientWorker implements Callable<ClientRunStats> {

        private final BenchmarkScenario scenario;

        private final String host;

        private final int port;

        private final int durationSeconds;

        private ClientWorker(BenchmarkScenario scenario, String host, int port, int durationSeconds) {
            this.scenario = scenario;
            this.host = host;
            this.port = port;
            this.durationSeconds = durationSeconds;
        }

        @Override
        public ClientRunStats call() {
            long sent = 0;
            long completed = 0;
            long errors = 0;
            long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(durationSeconds);
            try (Socket socket = new Socket(host, port);
                    BufferedInputStream inputStream = new BufferedInputStream(socket.getInputStream());
                    BufferedOutputStream outputStream = new BufferedOutputStream(socket.getOutputStream())) {
                socket.setTcpNoDelay(true);
                socket.setSoTimeout(Math.max(durationSeconds * 1000, 3000));
                while (System.nanoTime() < deadlineNanos) {
                    if (scenario.mode() == BenchmarkMode.COMMAND) {
                        write(outputStream, buildPayload(scenario));
                        sent++;
                    }
                    else {
                        int batchSize = Math.max(1, scenario.pipelineDepth());
                        for (int index = 0; index < batchSize; index++) {
                            write(outputStream, buildPayload(scenario));
                            sent++;
                        }
                        for (int index = 0; index < batchSize; index++) {
                            read(inputStream, scenario.protocol());
                            completed++;
                        }
                    }
                    throttleIfNecessary();
                }
            }
            catch (Exception e) {
                errors++;
            }
            return new ClientRunStats(sent, completed, errors);
        }

        private void throttleIfNecessary() throws InterruptedException {
            if (scenario.targetMessagesPerSecondPerConnection() <= 0) {
                return;
            }
            long sleepNanos = TimeUnit.SECONDS.toNanos(1) / scenario.targetMessagesPerSecondPerConnection();
            if (sleepNanos > 0) {
                TimeUnit.NANOSECONDS.sleep(sleepNanos);
            }
        }

        private byte[] buildPayload(BenchmarkScenario scenario) {
            return switch (scenario.protocol()) {
                case JSON -> buildJsonPayload(scenario);
                case STRING -> buildStringPayload(scenario);
            };
        }

        private byte[] buildJsonPayload(BenchmarkScenario scenario) {
            String messageType = scenario.mode() == BenchmarkMode.COMMAND ? "jsonBenchmarkCommand"
                    : "jsonBenchmarkRequest";
            String payload = buildSizedText(Math.max(32, scenario.messageSizeBytes() - 96));
            String json = "{\"messageType\":\"" + messageType + "\",\"payload\":\"" + payload + "\",\"requestKey\":\""
                    + UUID.randomUUID() + "\"}";
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            ByteBuffer buffer = ByteBuffer.allocate(4 + body.length);
            buffer.putInt(body.length);
            buffer.put(body);
            return buffer.array();
        }

        private byte[] buildStringPayload(BenchmarkScenario scenario) {
            String prefix = scenario.mode() == BenchmarkMode.COMMAND ? "cmd|" : "req|";
            String payload = prefix + buildSizedText(Math.max(16, scenario.messageSizeBytes() - prefix.length() - 1))
                    + System.lineSeparator();
            return payload.getBytes(StandardCharsets.UTF_8);
        }

        private void write(BufferedOutputStream outputStream, byte[] payload) throws IOException {
            outputStream.write(payload);
            outputStream.flush();
        }

        private void read(BufferedInputStream inputStream, BenchmarkProtocol protocol) throws IOException {
            if (protocol == BenchmarkProtocol.JSON) {
                byte[] header = inputStream.readNBytes(4);
                if (header.length < 4) {
                    throw new EOFException("json response header incomplete");
                }
                int length = ByteBuffer.wrap(header).getInt();
                byte[] body = inputStream.readNBytes(length);
                if (body.length < length) {
                    throw new EOFException("json response body incomplete");
                }
                return;
            }
            int current;
            int braceDepth = 0;
            boolean insideString = false;
            boolean escape = false;
            while ((current = inputStream.read()) >= 0) {
                char currentChar = (char) current;
                if (escape) {
                    escape = false;
                    continue;
                }
                if (currentChar == '\\') {
                    escape = true;
                    continue;
                }
                if (currentChar == '"') {
                    insideString = !insideString;
                    continue;
                }
                if (insideString) {
                    continue;
                }
                if (currentChar == '{') {
                    braceDepth++;
                }
                else if (currentChar == '}') {
                    braceDepth--;
                    if (braceDepth == 0) {
                        return;
                    }
                }
            }
            throw new EOFException("string response incomplete");
        }

        private String buildSizedText(int targetLength) {
            String seed = "abcdefghijklmnopqrstuvwxyz0123456789";
            StringBuilder builder = new StringBuilder(targetLength);
            while (builder.length() < targetLength) {
                builder.append(seed);
            }
            if (builder.length() > targetLength) {
                builder.setLength(targetLength);
            }
            return builder.toString();
        }

    }

}
