package agent.demo.common;

import agent.demo.common.util.SensitiveDataMasker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SensitiveDataMasker单元测试
 */
class SensitiveDataMaskerTest {

    @Test
    void testMaskPhones() {
        assertEquals("138****5678", SensitiveDataMasker.maskPhones("13812345678"));
        assertEquals("+86138****5678", SensitiveDataMasker.maskPhones("+8613812345678"));
        assertEquals("86138****5678", SensitiveDataMasker.maskPhones("8613812345678"));
        assertEquals("+86-138****5678", SensitiveDataMasker.maskPhones("+86-13812345678"));
        assertEquals("联系电话是138****5678，请尽快联系",
                SensitiveDataMasker.maskPhones("联系电话是13812345678，请尽快联系"));
        // 非手机号不脱敏
        assertEquals("12345678901", SensitiveDataMasker.maskPhones("12345678901"));
        // 长数字串中的11位不被误匹配
        assertEquals("9138123456780", SensitiveDataMasker.maskPhones("9138123456780"));
    }

    @Test
    void testMaskEmails() {
        assertEquals("z***@example.com", SensitiveDataMasker.maskEmails("zhangsan@example.com"));
        assertEquals("邮箱：t***@qq.com。", SensitiveDataMasker.maskEmails("邮箱：test123@qq.com。"));
        assertEquals("l***@sub.domain.org", SensitiveDataMasker.maskEmails("lisi@sub.domain.org"));
    }

    @Test
    void testMaskIdCards() {
        // 18位，末位数字
        assertEquals("110101********7234", SensitiveDataMasker.maskIdCards("110101199003077234"));
        // 18位，末位X
        assertEquals("110101********123X", SensitiveDataMasker.maskIdCards("11010119900307123X"));
        // 15位
        assertEquals("110101******123", SensitiveDataMasker.maskIdCards("110101900307123"));
        // 前后有其他数字时不误匹配
        assertEquals("9110101199003071234", SensitiveDataMasker.maskIdCards("9110101199003071234"));
    }

    @Test
    void testMaskBankCards() {
        // 19位卡号：保留前4后4，中间11个星号
        assertEquals("6222***********1234", SensitiveDataMasker.maskBankCards("6222021234567891234"));
        assertEquals("6228***********5678", SensitiveDataMasker.maskBankCards("6228480402564895678"));
        // 16位卡号：中间8个星号
        assertEquals("6222********5678", SensitiveDataMasker.maskBankCards("6222021234565678"));
        // 12位以下、20位以上不匹配
        assertEquals("123456789012", SensitiveDataMasker.maskBankCards("123456789012"));
        assertEquals("12345678901234567890", SensitiveDataMasker.maskBankCards("12345678901234567890"));
    }

    @Test
    void testMaskBankCardsStrict() {
        // 通过Luhn校验的16位卡号
        assertEquals("4242********4242", SensitiveDataMasker.maskBankCardsStrict("4242424242424242"));
        // 未通过Luhn校验的不脱敏
        assertEquals("6222021234567891234",
                SensitiveDataMasker.maskBankCardsStrict("6222021234567891234"));
    }

    @Test
    void testIsValidBankCard() {
        // 标准Luhn测试卡号（16位）
        assertTrue(SensitiveDataMasker.isValidBankCard("4242424242424242"));
        // 允许空格/短横线分隔
        assertTrue(SensitiveDataMasker.isValidBankCard("4242 4242 4242 4242"));
        // 长度不合法
        assertFalse(SensitiveDataMasker.isValidBankCard("123456789012"));
        // 未通过Luhn校验
        assertFalse(SensitiveDataMasker.isValidBankCard("4242424242424241"));
        assertFalse(SensitiveDataMasker.isValidBankCard(null));
        assertFalse(SensitiveDataMasker.isValidBankCard("abcd"));
    }

    @Test
    void testMask() {
        assertEquals("138****5678", SensitiveDataMasker.mask("13812345678", SensitiveDataMasker.MaskType.PHONE));
        assertEquals("z***@example.com", SensitiveDataMasker.mask("zhangsan@example.com", SensitiveDataMasker.MaskType.EMAIL));
    }

    @Test
    void testMaskAll() {
        String text = "客户张三，手机+8613812345678，邮箱zhangsan@example.com，"
                + "身份证11010119900307123X，银行卡6222021234567891234";
        String expected = "客户张三，手机+86138****5678，邮箱z***@example.com，"
                + "身份证110101********123X，银行卡6222***********1234";
        assertEquals(expected, SensitiveDataMasker.maskAll(text));
    }

    @Test
    void testMaskAllIdCardNotEatenByBankCard() {
        // 18位纯数字身份证应优先按身份证规则脱敏，而不是银行卡规则
        assertEquals("110101********7234", SensitiveDataMasker.maskAll("110101199003077234"));
    }

    @Test
    void testNullAndEmpty() {
        assertNull(SensitiveDataMasker.maskAll(null));
        assertEquals("", SensitiveDataMasker.maskAll(""));
        assertNull(SensitiveDataMasker.maskPhones(null));
        assertNull(SensitiveDataMasker.maskBankCards(null));
        assertNull(SensitiveDataMasker.maskEmails(null));
        assertNull(SensitiveDataMasker.maskIdCards(null));
    }
}
