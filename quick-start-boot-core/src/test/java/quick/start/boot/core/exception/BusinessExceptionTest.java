package quick.start.boot.core.exception;

import org.junit.jupiter.api.Test;
import quick.start.boot.core.enums.CommonErrorCode;
import quick.start.boot.core.utils.CheckUtil;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BusinessExceptionTest {

    @Test
    void usesDomainEnumAndPreservesCause() {
        Throwable cause = new IllegalStateException("internal details");
        BusinessException exception = new BusinessException(OrderErrorCode.ORDER_CLOSED, cause);

        assertThat(exception.getError()).isSameAs(OrderErrorCode.ORDER_CLOSED);
        assertThat(exception.getErrorCode()).isEqualTo("10001");
        assertThat(exception).hasMessage("订单已关闭").hasCause(cause);
    }

    @Test
    void canOverridePublicMessageWithoutChangingCode() {
        Throwable cause = new IllegalStateException("internal details");
        BusinessException exception = new BusinessException(CommonErrorCode.INVALID_ARGUMENT, "订单编号不能为空", cause);

        assertThat(exception.getErrorCode()).isEqualTo("1002");
        assertThat(exception).hasMessage("订单编号不能为空").hasCause(cause);
        assertThat(new BusinessException(OrderErrorCode.ORDER_CLOSED, "订单已取消")).hasMessage("订单已取消");
    }

    @Test
    void checkUtilAcceptsBusinessOwnedEnums() {
        assertThatExceptionOfType(BusinessException.class)
            .isThrownBy(() -> CheckUtil.notNull(null, OrderErrorCode.ORDER_CLOSED))
            .satisfies(exception -> assertThat(exception.getErrorCode()).isEqualTo("10001"));
        assertThatExceptionOfType(BusinessException.class)
            .isThrownBy(() -> CheckUtil.isTrue(false, CommonErrorCode.INVALID_ARGUMENT, "订单状态不正确"))
            .withMessage("订单状态不正确");
        CheckUtil.notNull("present", OrderErrorCode.ORDER_CLOSED);
    }

    @Test
    void rejectsMissingCodeAndMessage() {
        assertThatThrownBy(() -> new BusinessException(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new BusinessException(OrderErrorCode.ORDER_CLOSED, " "))
            .isInstanceOf(IllegalArgumentException.class);
        ErrorCode invalid = new ErrorCode() {
            @Override
            public String getCode() {
                return " ";
            }

            @Override
            public String getMessage() {
                return "错误";
            }
        };
        assertThatThrownBy(() -> new BusinessException(invalid)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void exceptionsRejectReservedSuccessCode() {
        ErrorCode success = new ErrorCode() {
            @Override
            public String getCode() {
                return "0";
            }

            @Override
            public String getMessage() {
                return "错误";
            }
        };
        assertThatThrownBy(() -> new BusinessException(success)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BaseException(success) {
        }).isInstanceOf(IllegalArgumentException.class);
    }

    enum OrderErrorCode implements ErrorCode {

        ORDER_CLOSED;

        @Override
        public String getCode() {
            return "10001";
        }

        @Override
        public String getMessage() {
            return "订单已关闭";
        }

    }

}
