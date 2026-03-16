package quick.start.boot.json.core.support;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * JSON Mapper 通用配置项。
 * <p>
 * 该类承载运行时默认配置与非 Spring 场景下的统一默认值，避免多处定义不一致。
 */
public class JsonMapperSettings {

    private String dateFormat = "yyyy-MM-dd HH:mm:ss";
    private String localDateTimeFormat = "yyyy-MM-dd HH:mm:ss";
    private String timeZone;
    private boolean prettyPrint;
    private boolean writeDatesAsTimestamps;
    private boolean escapeNonAscii;
    private JsonInclude.Include serializationInclusion = JsonInclude.Include.NON_NULL;
    private boolean sortProperties;
    private boolean failOnUnknownProperties;
    private boolean acceptEmptyStringAsNull = true;
    private boolean failOnNumbersForEnums;
    private boolean fieldVisibility;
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
