package quick.start.boot.core.utils;

/**
 * <p>ReadBufferUtil .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/12/21    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/12/21 09:57
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */

import java.util.Arrays;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.function.Consumer;

import com.xy.app.enums.DevInfoEnums;
import com.xy.app.enums.MsgDataEnums;
import com.xy.app.iotclient.enums.PayLoadTypeEnums;
import com.xy.app.iotclient.msg.MsgData;
import com.xy.app.util.CalcUtil;
import com.xy.app.util.CheckUtil;

import org.springframework.util.Assert;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/**
 * 读取功能类
 */
@Getter
@Setter
@Slf4j
public class ReadBufferUtil {
    /**
     * 读取数据类
     */
    private final ArrayBlockingQueue<byte[]> buffList = new ArrayBlockingQueue<>(200);
    /**
     * 处理客户端的消息
     */
    private boolean client = true;
    /**
     * 协议类型
     * 默认为mavlink协议
     */
    @Setter
    @Getter
    private MsgDataEnums msgDataEnums = MsgDataEnums.MAVLINK;
    /**
     * 设备ID
     */
    @Setter
    @Getter
    private String clientId;
    /**
     * 消费生产好的数据对象
     */
    @Setter
    private Consumer<MsgData> product;
    /**
     * 未读取的数据大小
     */
    private int noReadSize = 0;
    /**
     * 目前正在读取的数据
     */
    private byte[] curRead = null;
    /**
     * 目前上次正在读取的数据
     */
    private byte[] lastRead = null;
    /**
     * 当前正在解析的包
     */
    private MsgData curMsgData = null;
    /**
     * 当前游标
     */
    @Setter
    private int cursor = 1;

    public ReadBufferUtil() {

    }

    public ReadBufferUtil(Consumer<MsgData> product) {
        this.product = product;
    }

    public ReadBufferUtil(MsgDataEnums msgDataEnums) {
        this.msgDataEnums = msgDataEnums;
    }

    public ReadBufferUtil(MsgDataEnums msgDataEnums, Consumer<MsgData> product) {
        this.msgDataEnums = msgDataEnums;
        this.product = product;
    }

    public static void main(String[] args) {
        //        byte[] data = new byte[]{24, 70, 0, 0, 72, 70, 0, 0, 0, 0};//
        //        System.out.println(CalcUtil.ascBytesToVisString(data));
        //        byte[] frameData = CalcUtil.hexStringToByteArray("FD 15 00 00 00 0F 0F 64 00 00 00 00 00 00 00 00 4B 55 2D 31 54 31 52 20 20 20 20 20 20 20 20 32 17");
        byte[] frameData = new byte[]{0, 0, 0, 15, 15, 100, 0, 0, 69, 65, 48, 52, 53, 45, 84, 81, 50, 45, 50, 53, 52, 51, 67, 45, 51, 53, 89, 56, 45, 65, 69, 65, 52, 51, 48, 57, 53, 0, 75, 85, 45, 49, 84, 49, 82, 32, 32, 32, 32, 32, 32, 32, 32, -73, 110};
        ReadBufferUtil readBufferUtil = new ReadBufferUtil(MsgDataEnums.MAVLINK);
        readBufferUtil.setProduct(item -> {
            System.out.println("解析成功");
            System.out.println(JSONObject.toJSONString(item.getPayLoad()));
        });
        readBufferUtil.setClient(false);
        readBufferUtil.append(frameData);
        try {
            readBufferUtil.parsePack();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        System.out.println(CheckUtil.calcCrc(frameData));
        System.out.println(Arrays.toString(frameData));
        //        System.out.println(CalcUtil.bytesToShort(new byte[]{ 47,19},true));
    }

    /**
     * 添加数据
     *
     * @param data
     */
    public void append(byte[] data) {
        try {
            buffList.add(data);
            noReadSize += data.length;
        } catch (Exception e) {
            log.error("解析队列已满，重置");
            buffList.clear();
            curRead = null;
            lastRead = null;
            curMsgData = null;
            cursor = 0;
            noReadSize = 0;
        }
    }

    /**
     * 移动游标
     */
    public void moveCursor(int step) {
        cursor += step;
        noReadSize -= step;
        if (cursor < 0 && lastRead != null) {
            curRead = lastRead;
            cursor = curRead.length + cursor;
            lastRead = null;
        } else if (cursor < 0) {
            cursor = 0;
        }
    }

    /**
     * 找到数据头
     *
     * @return
     */
    public boolean findHead() {
        boolean result = false;
        lp:
        while (true) {
            if (curRead != null && cursor < curRead.length) {
                //还有未读完的数据
                for (int i = cursor; i < curRead.length; i++) {
                    noReadSize--;
                    if ((curRead[i] & 0xff) == msgDataEnums.getHead()) {
                        cursor = i + 1;
                        result = true;
                        break lp;
                    }
                    cursor++;
                }
            }
            cursor = 0;
            byte[] poll = buffList.poll();
            if (poll == null) {
                break;
            }
            for (int i = 0; i < poll.length; i++) {
                noReadSize--;
                if ((poll[i] & 0xff) == msgDataEnums.getHead()) {
                    //找到头 10 1
                    cursor = i + 1;
                    result = true;
                    curRead = poll;
                    break lp;
                }
            }
        }
        return result;
    }

    /**
     * 读取INT数据
     *
     * @param little 是否为小端
     * @return
     */
    public int readInt(boolean little) throws Exception {
        byte[] read = read(4);
        return CalcUtil.bytesToInt(read, little);
    }

    /**
     * 读取INT数据 3个字节 自动补全
     *
     * @param little 是否为小端
     * @return
     */
    public int readInt3(boolean little) throws Exception {
        byte[] read = read(3);
        return CalcUtil.bytes3ToInt(read, little);
    }

    /**
     * 读取Short数据
     *
     * @param little 是否为小端
     * @return
     */
    public short readShort(boolean little) throws Exception {
        byte[] read = read(2);
        return CalcUtil.bytesToShort(read, little);
    }

    /**
     * 读取一个字节 有符号
     *
     * @return
     */
    public byte readByte() throws Exception {
        byte[] read = read(1);
        return read[0];
    }

    /**
     * 读取一个字节 无符号
     *
     * @return
     */
    public int readUnByte() throws Exception {
        byte[] read = read(1);
        return read[0] & 0xff;
    }

    /**
     * 读取布尔类型数据
     *
     * @return
     */
    public boolean readBool() throws Exception {
        byte[] read = read(1);
        return read[0] == 0x01;
    }

    /**
     * 读取字符串
     *
     * @param len
     * @return
     */
    public String readString(int len) throws Exception {
        byte[] read = read(Math.min(len, noReadSize));
        return CalcUtil.ascBytesToVisString(read);
    }

    /**
     * 读取浮点数
     *
     * @return
     */
    public float readFloat() throws Exception {
        byte[] read = read(4);
        return CalcUtil.bytesToFloat(read, true);
    }

    /**
     * 读取浮点数 双精度
     *
     * @return
     */
    public double readDouble() throws Exception {
        byte[] read = read(8);
        return CalcUtil.bytesToDouble(read, true);
    }

    /**
     * 读取长整型
     *
     * @return
     * @throws Exception
     */
    public long readLong() throws Exception {
        byte[] read = read(8);
        return CalcUtil.bytesToLong(read, true);
    }

    /**
     * 读取固定长度的数据
     *
     * @param len
     * @return
     */
    public byte[] read(int len) throws Exception {
        Assert.isTrue(noReadSize >= len, "剩余数据不足以读取");
        byte[] result = new byte[len];
        int remainLen = len;
        int startIndex = 0;
        while (hasNextData()) {
            int readLen = Math.min(remainLen, curRead.length - cursor);
            System.arraycopy(curRead, cursor, result, startIndex, readLen);
            remainLen -= readLen;
            moveCursor(readLen);
            if (cursor >= curRead.length) {
                lastRead = curRead;
                curRead = null;
            }
            if (remainLen <= 0) {
                break;
            }
            startIndex += readLen;
        }
        return result;
    }

    /**
     * 读取下一个数据
     */
    public boolean hasNextData() throws Exception {
        if (curRead == null || curRead.length <= cursor) {
            cursor = 0;
            lastRead = curRead;
            curRead = buffList.poll();
        }
        return curRead != null;
    }

    /**
     * 解析一个包
     */
    public synchronized void parsePack() throws Exception {
        if (curMsgData != null) {
            //上一个没解析完的数据
            if (curMsgData.getPayLen() == 0) {
                //没有解析到长度 先解析长度
                parsePayLen();
            }
            //根据长度解析载荷
            parsePayLoad();
            return;
        }
        //当前没有解析包 找到包头
        boolean head = findHead();
        if (head) {
            curMsgData = msgDataEnums.generateIns();
            curMsgData.setClient(client);
            curMsgData.setHead(msgDataEnums.getHead());
            parsePayLen();
            parsePayLoad();
        }
    }

    private void parsePayLen() throws Exception {
        byte[] read = read(msgDataEnums.getPayLenSize());
        curMsgData.setPayLen(CalcUtil.bytesToInt(read, true));
    }

    private void parsePayLoad() throws Exception {
        if (curMsgData.getPayLen() > 500) {
            //读到错误的数据 放弃当前数据 重新找包
            curMsgData = null;
            parsePack();
            return;
        }
        byte[] read = read(curMsgData.getLen() - msgDataEnums.getPayLenSize() - 1);
        try {
            if (curMsgData.parse(read)) {
                productPack();
            }
        } catch (Exception e) {
            log.error("解包异常：", e);
        }
        curMsgData = null;
        //继续自调用 判断是否还有包
        parsePack();
    }

    private void productPack() {
        DevInfoEnums devInfoEnum = PayLoadTypeEnums.findDevInfoEnum(curMsgData.getMsgId());
        if (devInfoEnum != null) {
            log.info("解析结果:{}", devInfoEnum.name());
        }
        if (product != null) {
            product.accept(curMsgData);
        }
    }
}
