package quick.start.boot.sensitive.core;

public interface SensitiveStrategy {
    /**
     * 脱敏方法
     *
     * @param original 原始数据
     * @return 脱敏后的数据
     */
    String desensitize(String original);

    String getSensitiveStrategyName();
}