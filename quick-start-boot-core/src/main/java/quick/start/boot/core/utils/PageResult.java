/*
 * Copyright 2024 FA-Software (Shanghai) Co., Ltd. All Rights Reserved.
 *
 * Licensed under the FA-Software License, Version 1.0;
 * https://www.fa-software.com/licenses/LICENSE-1.0
 */
package quick.start.boot.core.utils;

import java.io.Serializable;
import java.util.function.Function;

import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.experimental.Tolerate;

/**
 * Page分页对象涉及到数据类型转换，可以采用当前类中的函数式接口进行转换
 *
 * @author zhangqh
 * @date 2023/7/18 0018 10:07
 */
@Getter
@Builder(access = AccessLevel.PACKAGE)
public final class PageResult<T> implements Serializable {

    private int code;

    private String msg;

    private T data;

    // 异常仅用于进程内转换，不能把堆栈、cause 和内部消息输出到接口。
    @JsonIgnore
    private Throwable error;

    public <R> PageResult<R> map(Function<T, R> func) {
        return PageResultConvert.map(this, func);
    }

    @Tolerate
    private PageResult() {

    }

    public static class PageResultConvert {

        public static <T, R> PageResult<R> map(PageResult<T> pageResult, Function<T, R> func) {
            if (pageResult == null) {
                throw new IllegalArgumentException("Result cannot be null");
            }

            // 如果原始 Result 包含错误，则直接返回错误，不执行转换
            if (pageResult.getError() != null) {
                return PageResult.<R>builder()
                    .code(pageResult.getCode())
                    .msg(pageResult.getMsg())
                    .error(pageResult.getError())
                    .build();
            }

            // 转换 data 字段到新类型 R
            R newData;
            try {
                newData = func.apply(pageResult.getData());
            }
            catch (Exception e) {
                // 如果转换过程中出现异常，记录错误并返回
                return PageResult.<R>builder().code(pageResult.getCode()).msg(pageResult.getMsg()).error(e).build();
            }

            // 构建新的 Result 对象
            return PageResult.<R>builder().code(pageResult.getCode()).msg(pageResult.getMsg()).data(newData).build();
        }

    }

}
