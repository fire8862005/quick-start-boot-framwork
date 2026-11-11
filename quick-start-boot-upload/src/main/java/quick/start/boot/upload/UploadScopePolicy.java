package quick.start.boot.upload;

/** 业务范围校验扩展点；动态租户可查询租户目录，拒绝不存在或停用的范围。 */
@FunctionalInterface
public interface UploadScopePolicy {

    void check(String scope);

    /** 不自动修剪或改大小写，避免同一身份被映射到不同任务范围。 */
    static String requireValid(String scope) {
        if (scope == null || !scope.matches("[A-Za-z0-9][A-Za-z0-9:_/-]{0,127}")) {
            throw new IllegalArgumentException(
                    "Invalid upload scope: use 1-128 ASCII letters/digits or : _ / -, starting with a letter/digit; "
                            + "derive it from the authenticated tenant/user, for example tenant:42/user:7");
        }
        return scope;
    }

}
