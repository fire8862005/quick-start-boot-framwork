package quick.start.boot.excel;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/** 限制本次消费字节，区分源流故障与超限；不取得调用方流的所有权，跳过也通过 read 计数。 */
final class ExcelInputStream extends InputStream {

    private final InputStream input;

    private final long maximum;

    private long count;

    private boolean exceeded;

    private IOException failure;

    ExcelInputStream(InputStream input, long maximum) {
        this.input = input;
        this.maximum = maximum;
    }

    @Override
    public int read() throws IOException {
        byte[] value = new byte[1];
        return read(value, 0, 1) == -1 ? -1 : value[0] & 0xff;
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
        Objects.checkFromIndexSize(offset, length, bytes.length);
        if (length == 0) {
            return 0;
        }
        int allowed = (int) Math.min(length, maximum - count);
        int read = readSource(bytes, offset, allowed == 0 ? 1 : allowed);
        if (read > 0) {
            if (count == maximum) {
                exceeded = true;
                throw new IOException("Excel input byte limit exceeded");
            }
            count += read;
        }
        return read;
    }

    private int readSource(byte[] bytes, int offset, int length) throws IOException {
        try {
            return input.read(bytes, offset, length);
        }
        catch (IOException exception) {
            failure = exception;
            throw exception;
        }
    }

    boolean exceeded() {
        return exceeded;
    }

    IOException failure() {
        return failure;
    }

}
