package quick.start.boot.masking.core.builtin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.masking.api.MaskingContext;
import quick.start.boot.masking.api.MaskingStrategy;

class BuiltinMaskingStrategyTest {

    @ParameterizedTest
    @MethodSource("strategies")
    void shouldMatchDefinedBuiltinBehavior(MaskingStrategy strategy, String source, String expected) {
        assertThat(strategy.mask(source)).isEqualTo(expected);
    }

    @Test
    void shouldAlwaysMaskByDefault() {
        AlwaysMaskingPolicy policy = new AlwaysMaskingPolicy();
        assertThat(policy.shouldMask(new MaskingContext(this, "value", "source", IdCardMaskingStrategy.class)))
                .isTrue();
    }

    @Test
    void shouldKeepIdCardAndAddressParametersStable() {
        assertThat(new IdCardMaskingStrategy().mask("51343620000320711X"))
                .isEqualTo("513***********711X");
        assertThat(new AddressMaskingStrategy().mask("北京市海淀区西直门外大街"))
                .isEqualTo("北京市海********");
    }

    @ParameterizedTest
    @MethodSource("emptyInputStrategies")
    void shouldDefineEmptyInputBehavior(MaskingStrategy strategy, String expected) {
        assertThat(strategy.mask("")).isEqualTo(expected);
    }

    static Stream<Arguments> emptyInputStrategies() {
        return Stream.of(
                Arguments.of(new IdCardMaskingStrategy(), ""),
                Arguments.of(new MobilePhoneMaskingStrategy(), ""),
                Arguments.of(new AddressMaskingStrategy(), ""),
                Arguments.of(new EmailMaskingStrategy(), ""),
                Arguments.of(new BankCardMaskingStrategy(), ""),
                Arguments.of(new ChineseNameMaskingStrategy(), ""),
                Arguments.of(new FixedPhoneMaskingStrategy(), ""),
                Arguments.of(new UserIdMaskingStrategy(), ""),
                Arguments.of(new PasswordMaskingStrategy(), ""),
                Arguments.of(new Ipv4MaskingStrategy(), ""),
                Arguments.of(new Ipv6MaskingStrategy(), ""),
                Arguments.of(new CarLicenseMaskingStrategy(), ""),
                Arguments.of(new FirstCharacterMaskingStrategy(), ""),
                Arguments.of(new EmptyStringMaskingStrategy(), ""),
                Arguments.of(new NullMaskingStrategy(), null));
    }

    static Stream<Arguments> strategies() {
        String idCard = "51343620000320711X";
        String mobilePhone = "13512345678";
        String address = "北京市海淀区西直门外大街";
        return Stream.of(
                Arguments.of(new IdCardMaskingStrategy(), idCard, DesensitizedUtil.idCardNum(idCard, 3, 4)),
                Arguments.of(new MobilePhoneMaskingStrategy(), mobilePhone, DesensitizedUtil.mobilePhone(mobilePhone)),
                Arguments.of(new AddressMaskingStrategy(), address, DesensitizedUtil.address(address, 8)),
                Arguments.of(new EmailMaskingStrategy(), "demo@example.com", DesensitizedUtil.email("demo@example.com")),
                Arguments.of(new BankCardMaskingStrategy(), "6222021234567890123", DesensitizedUtil.bankCard("6222021234567890123")),
                Arguments.of(new ChineseNameMaskingStrategy(), "张三丰", DesensitizedUtil.chineseName("张三丰")),
                Arguments.of(new FixedPhoneMaskingStrategy(), "01012345678", DesensitizedUtil.fixedPhone("01012345678")),
                Arguments.of(new UserIdMaskingStrategy(), "9527", String.valueOf(DesensitizedUtil.userId())),
                Arguments.of(new PasswordMaskingStrategy(), "password", DesensitizedUtil.password("password")),
                Arguments.of(new Ipv4MaskingStrategy(), "192.168.1.1", DesensitizedUtil.ipv4("192.168.1.1")),
                Arguments.of(new Ipv6MaskingStrategy(), "2001:db8::1", DesensitizedUtil.ipv6("2001:db8::1")),
                Arguments.of(new CarLicenseMaskingStrategy(), "沪A12345", DesensitizedUtil.carLicense("沪A12345")),
                Arguments.of(new FirstCharacterMaskingStrategy(), "张三丰", DesensitizedUtil.firstMask("张三丰")),
                Arguments.of(new EmptyStringMaskingStrategy(), "source", ""),
                Arguments.of(new NullMaskingStrategy(), "source", null));
    }
}
