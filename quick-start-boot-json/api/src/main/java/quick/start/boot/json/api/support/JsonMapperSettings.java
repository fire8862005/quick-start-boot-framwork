package quick.start.boot.json.api.support;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * JSON Mapper 通用配置项。
 * <p>
 * 面向非 Spring 场景或其他框架模块公开统一的 JSON 默认设置， 让调用方不必直接依赖 `json-core` 也能复用同一套 JSON 行为约定。
 */
public class JsonMapperSettings {

    /**
     * `java.util.Date` 等传统时间类型的输出格式。
     */
    private String dateFormat = "yyyy-MM-dd HH:mm:ss";

    /**
     * `LocalDateTime` 的输出与输入格式。
     */
    private String localDateTimeFormat = "yyyy-MM-dd HH:mm:ss";

    /**
     * 时区标识；为空时回退到当前 JVM 默认时区。
     */
    private String timeZone;

    /**
     * 是否输出格式化 JSON。
     */
    private boolean prettyPrint;

    /**
     * 是否将时间类型输出为时间戳。
     */
    private boolean writeDatesAsTimestamps;

    /**
     * 是否对非 ASCII 字符做转义。
     */
    private boolean escapeNonAscii;

    /**
     * 序列化包含策略，例如忽略 null 字段。
     */
    private JsonInclude.Include serializationInclusion = JsonInclude.Include.NON_NULL;

    /**
     * 是否按字母顺序稳定输出属性。
     */
    private boolean sortProperties;

    /**
     * 反序列化时遇到未知字段是否直接失败。
     */
    private boolean failOnUnknownProperties;

    /**
     * 是否把空字符串视为 null 对象。
     */
    private boolean acceptEmptyStringAsNull = true;

    /**
     * 反序列化枚举时，是否禁止使用数值序号。
     */
    private boolean failOnNumbersForEnums;

    /**
     * 是否启用“仅字段可见”的 Jackson 属性发现模式。
     */
    private boolean fieldVisibility;

    /**
     * 是否将存在前端精度风险的大整数序列化为字符串。
     */
    private boolean safeNumberToString = true;

    public String getDateFormat() {
        return dateFormat;
    }

    public void setDateFormat(String dateFormat) {
        this.dateFormat = dateFormat;
    }

    public String getLocalDateTimeFormat() {
        return localDateTimeFormat;
    }

    public void setLocalDateTimeFormat(String localDateTimeFormat) {
        this.localDateTimeFormat = localDateTimeFormat;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public void setTimeZone(String timeZone) {
        this.timeZone = timeZone;
    }

    public boolean isPrettyPrint() {
        return prettyPrint;
    }

    public void setPrettyPrint(boolean prettyPrint) {
        this.prettyPrint = prettyPrint;
    }

    public boolean isWriteDatesAsTimestamps() {
        return writeDatesAsTimestamps;
    }

    public void setWriteDatesAsTimestamps(boolean writeDatesAsTimestamps) {
        this.writeDatesAsTimestamps = writeDatesAsTimestamps;
    }

    public boolean isEscapeNonAscii() {
        return escapeNonAscii;
    }

    public void setEscapeNonAscii(boolean escapeNonAscii) {
        this.escapeNonAscii = escapeNonAscii;
    }

    public JsonInclude.Include getSerializationInclusion() {
        return serializationInclusion;
    }

    public void setSerializationInclusion(JsonInclude.Include serializationInclusion) {
        this.serializationInclusion = serializationInclusion;
    }

    public boolean isSortProperties() {
        return sortProperties;
    }

    public void setSortProperties(boolean sortProperties) {
        this.sortProperties = sortProperties;
    }

    public boolean isFailOnUnknownProperties() {
        return failOnUnknownProperties;
    }

    public void setFailOnUnknownProperties(boolean failOnUnknownProperties) {
        this.failOnUnknownProperties = failOnUnknownProperties;
    }

    public boolean isAcceptEmptyStringAsNull() {
        return acceptEmptyStringAsNull;
    }

    public void setAcceptEmptyStringAsNull(boolean acceptEmptyStringAsNull) {
        this.acceptEmptyStringAsNull = acceptEmptyStringAsNull;
    }

    public boolean isFailOnNumbersForEnums() {
        return failOnNumbersForEnums;
    }

    public void setFailOnNumbersForEnums(boolean failOnNumbersForEnums) {
        this.failOnNumbersForEnums = failOnNumbersForEnums;
    }

    public boolean isFieldVisibility() {
        return fieldVisibility;
    }

    public void setFieldVisibility(boolean fieldVisibility) {
        this.fieldVisibility = fieldVisibility;
    }

    public boolean isSafeNumberToString() {
        return safeNumberToString;
    }

    public void setSafeNumberToString(boolean safeNumberToString) {
        this.safeNumberToString = safeNumberToString;
    }

}
