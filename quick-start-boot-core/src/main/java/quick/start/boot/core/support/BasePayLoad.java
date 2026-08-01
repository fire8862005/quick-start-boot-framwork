package quick.start.boot.core.support;

/**
 * <p>BasePayLoad .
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
 * @date 2025/12/21 09:21
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */

import java.io.Serializable;
import java.lang.reflect.Field;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;

import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.aop.annotation.CmdData;
import quick.start.boot.core.enums.MsgDataEnums;
import quick.start.boot.core.struct.MsgData;
import quick.start.boot.core.utils.ByteBitUtil;
import quick.start.boot.core.utils.ReadBufferUtil;
import quick.start.boot.core.utils.WriteBufferUtil;

@Slf4j
public abstract class BasePayLoad implements PayLoad, Serializable {

    Integer curLen = null;

    @SneakyThrows
    @Override
    public int getLen() {
        if (curLen != null) {
            return curLen;
        }
        int total = 0;
        Field[] fields = this.getClass().getDeclaredFields();
        for (Field field : fields) {
            CmdData annotation = field.getAnnotation(CmdData.class);
            if (annotation == null) {
                continue;
            }
            Class<?> dataType = annotation.dataType();
            if (dataType == null || dataType == void.class) {
                dataType = field.getType();
            }
            field.setAccessible(true);
            if (dataType == String.class) {
                total += annotation.minLen();
            }
            else if (dataType == byte.class || dataType == Byte.class) {
                total++;
            }
            else if (dataType == boolean.class || dataType == Boolean.class) {
                total++;
            }
            else if (dataType == short.class || dataType == Short.class) {
                total += 2;
            }
            else if (dataType == int.class || dataType == Integer.class) {
                total += 4;
            }
            else if (dataType == float.class || dataType == Float.class) {
                total += 4;
            }
            else if (dataType == double.class || dataType == Double.class) {
                total += 8;
            }
            else if (dataType == long.class || dataType == Long.class) {
                total += 8;
            }
            else if (BasePayLoad.class.isAssignableFrom(dataType)) {
                // 判断是否为BasePayLoad 实现类
                BasePayLoad payload = (BasePayLoad) field.get(this);
                total += payload.getLen();
            }
        }
        curLen = total;
        return total;
    }

    @SneakyThrows
    @Override
    public byte[] getBytes() {
        WriteBufferUtil writeBufferUtil = new WriteBufferUtil(getLen());
        Class<? extends BasePayLoad> curClass = this.getClass();
        Field[] fields = curClass.getDeclaredFields();
        // 需要先将所有bit位找出来后 修改对应的 value 对象
        ByteBitUtil byteBitUtil = null;
        String curBitName = "";
        for (Field field : fields) {
            CmdData annotation = field.getAnnotation(CmdData.class);
            if (annotation == null || annotation.dataType() != BitSet.class) {
                continue;
            }
            if (!curBitName.equals(annotation.bitName())) {
                // 到达下一个bit 设置上一个bit
                if (byteBitUtil != null) {
                    Field targetField = curClass.getDeclaredField(curBitName);
                    targetField.setAccessible(true);
                    targetField.set(this, byteBitUtil.toByte());
                }
                byteBitUtil = new ByteBitUtil();
                curBitName = annotation.bitName();
            }
            if (byteBitUtil == null) {
                continue;
            }
            field.setAccessible(true);
            int value = field.getInt(this); // 101
            String[] split = Integer.toBinaryString(value).split("");
            byteBitUtil.set(annotation.bitStart(), split);
        }
        if (StringUtils.isNotBlank(curBitName) && byteBitUtil != null) {
            Field targetField = curClass.getDeclaredField(curBitName);
            targetField.setAccessible(true);
            targetField.set(this, byteBitUtil.toByte());
        }
        for (Field field : fields) {
            CmdData annotation = field.getAnnotation(CmdData.class);
            if (annotation == null) {
                continue;
            }
            Class<?> dataType = annotation.dataType();
            if (dataType == null || dataType == void.class) {
                dataType = field.getType();
            }
            field.setAccessible(true);
            if (dataType == String.class) {
                writeBufferUtil.writeStr((String) field.get(this), annotation.minLen());
            }
            else if (dataType == boolean.class || dataType == Boolean.class) {
                writeBufferUtil.writeBool((boolean) field.get(this));
            }
            else if (dataType == byte.class || dataType == Byte.class) {
                if (field.getType() == int.class || field.getType() == Integer.class) {
                    writeBufferUtil.writeByte((byte) field.getInt(this));
                }
                else {
                    writeBufferUtil.writeByte(field.getByte(this));
                }

            }
            else if (dataType == short.class || dataType == Short.class) {
                writeBufferUtil.writeShort(field.getShort(this));
            }
            else if (dataType == int.class || dataType == Integer.class) {
                writeBufferUtil.writeInt(field.getInt(this));
            }
            else if (dataType == float.class || dataType == Float.class) {
                writeBufferUtil.writeFloat(field.getFloat(this));
            }
            else if (dataType == double.class || dataType == Double.class) {
                writeBufferUtil.writeDouble(field.getDouble(this));
            }
            else if (dataType == long.class || dataType == Long.class) {
                writeBufferUtil.writeLong(field.getLong(this));
            }
            else if (BasePayLoad.class.isAssignableFrom(dataType)) {
                // 判断是否为BasePayLoad 实现类
                BasePayLoad payload = (BasePayLoad) field.get(this);
                writeBufferUtil.writeBytes(payload.getBytes());
            }
        }
        return writeBufferUtil.getResult();
    }

    @SneakyThrows
    @Override
    public void parse(byte[] data) {
        // 获取当前所有设备属性
        ReadBufferUtil readBufferUtil = new ReadBufferUtil();
        readBufferUtil.append(data);
        Class<? extends BasePayLoad> curClass = this.getClass();
        Field[] fields = curClass.getDeclaredFields();
        Map<String, ByteBitUtil> byteBitUtilMap = new HashMap<>();
        try {
            for (Field field : fields) {
                CmdData annotation = field.getAnnotation(CmdData.class);
                if (annotation == null) {
                    continue;
                }
                Class<?> dataType = annotation.dataType();
                if (dataType == null || dataType == void.class) {
                    dataType = field.getType();
                }
                field.setAccessible(true);
                if (dataType == String.class) {
                    String value = readBufferUtil.readString(annotation.minLen());
                    field.set(this, value);
                }
                else if (dataType == BitSet.class) {
                    int bitLen = annotation.bitLen();
                    String bitName = annotation.bitName();
                    if (bitName == null || bitName.isEmpty()) {
                        throw new RuntimeException("BitSet 类型需指定 bitName");
                    }
                    int start = annotation.bitStart();
                    ByteBitUtil byteBitUtil = byteBitUtilMap.get(bitName);
                    if (byteBitUtil == null) {
                        Field targetField = curClass.getDeclaredField(bitName);
                        targetField.setAccessible(true);
                        int target = targetField.getInt(this);
                        byteBitUtil = new ByteBitUtil(target);
                        byteBitUtilMap.put(bitName, byteBitUtil);
                    }
                    int value = byteBitUtil.getInt(start, bitLen);
                    field.setInt(this, value);
                }
                else if (dataType == boolean.class || dataType == Boolean.class) {
                    field.set(this, readBufferUtil.readBool());
                }
                else if (dataType == byte.class || dataType == Byte.class) {
                    if (field.getType() == int.class || field.getType() == Integer.class) {
                        field.setInt(this, readBufferUtil.readByte() & 0xff);
                    }
                    else {
                        field.setByte(this, readBufferUtil.readByte());
                    }
                }
                else if (dataType == short.class || dataType == Short.class) {
                    field.setShort(this, readBufferUtil.readShort(true));
                }
                else if (dataType == int.class || dataType == Integer.class) {
                    int i = readBufferUtil.readInt(true);
                    field.setInt(this, i);
                }
                else if (dataType == float.class || dataType == Float.class) {
                    float value = readBufferUtil.readFloat();
                    field.setFloat(this, value);
                }
                else if (dataType == double.class || dataType == Double.class) {
                    double value = readBufferUtil.readDouble();
                    field.setDouble(this, value);
                }
                else if (dataType == long.class || dataType == Long.class) {
                    long value = readBufferUtil.readLong();
                    field.setLong(this, value);
                }
                else if (BasePayLoad.class.isAssignableFrom(dataType)) {
                    // 判断是否为BasePayLoad 实现类
                    BasePayLoad payload = (BasePayLoad) field.get(this);
                    if (payload == null) {
                        payload = (BasePayLoad) dataType.newInstance();
                    }
                    byte[] read = readBufferUtil.read(payload.getLen());
                    payload.parse(read);
                    field.set(this, payload);
                }
            }
        }
        catch (Exception e) {
            log.info("解析部分数据完成");
        }
    }

    /**
     * * 构建指令
     * @param seq 序列号
     * @param sysId 系统ID
     * @param cmpId 组件ID
     * @param msgId 消息ID
     * @param msgDataEnums 通讯协议
     * @return
     * @throws Exception
     */
    @Override
    public MsgData build(int seq, int sysId, int cmpId, int msgId, MsgDataEnums msgDataEnums) throws Exception {
        return msgDataEnums.build(seq, sysId, cmpId, msgId, this);
    }

    /**
     * * 将map对象转换为当前对象属性 * @param dataMap
     */
    @SneakyThrows
    @Override
    public void parse(Map<String, Object> dataMap) {
        Class<? extends BasePayLoad> curClass = this.getClass();
        Field[] fields = curClass.getDeclaredFields();
        for (Field field : fields) {
            CmdData annotation = field.getAnnotation(CmdData.class);
            if (annotation == null) {
                continue;
            }
            Class<?> dataType = annotation.dataType();
            if (dataType == null || dataType == void.class) {
                dataType = field.getType();
            }
            field.setAccessible(true);
            Object paramData = dataMap.get(field.getName());
            if (paramData == null) {
                continue;
            }
            if (paramData.getClass() == field.getType()) {
                field.set(this, paramData);
            }
            else {
                String format = String.valueOf(paramData).trim();
                if (dataType == String.class) {
                    field.set(this, format);
                }
                else if (dataType == BitSet.class) {
                    field.setInt(this, Integer.parseInt(format));
                }
                else if (dataType == boolean.class || dataType == Boolean.class) {
                    field.set(this, format.equals("1") || format.equals("true"));
                }
                else if (dataType == byte.class || dataType == Byte.class) {
                    if (field.getType() == int.class || field.getType() == Integer.class) {
                        field.setInt(this, Integer.parseInt(format));
                    }
                    else {
                        field.setByte(this, Byte.parseByte(format));
                    }
                }
                else if (dataType == short.class || dataType == Short.class) {
                    field.setShort(this, Short.parseShort(format));
                }
                else if (dataType == int.class || dataType == Integer.class) {
                    field.setInt(this, Integer.parseInt(format));
                }
                else if (dataType == float.class || dataType == Float.class) {
                    field.setFloat(this, Float.parseFloat(format));
                }
                else if (dataType == double.class || dataType == Double.class) {
                    field.setDouble(this, Double.parseDouble(format));
                }
                else if (dataType == long.class || dataType == Long.class) {
                    field.setLong(this, Long.parseLong(format));
                }
            }
        }
    }

}
