package agent.demo.common.util;

import java.util.regex.Pattern;

/**
 * 敏感信息脱敏工具类
 * 支持识别并脱敏：银行卡号、手机号、邮箱、身份证号（15位/18位）
 *
 * <p>识别规则说明：
 * <ul>
 *   <li>银行卡号：13~19位纯数字。卡号前6位（新规范8位）为BIN（发卡行识别码），
 *       由银联/卡组织分配，同一家银行的卡种前缀固定，但BIN表庞大且持续更新，不适合枚举；
 *       最后一位为Luhn校验位，可通过 {@link #isValidBankCard(String)} 做严格校验以降低误报</li>
 *   <li>手机号：1[3-9]开头的11位数字，支持 +86 / 86 / +86- 前缀</li>
 *   <li>邮箱：标准 RFC 5322 子集格式</li>
 *   <li>身份证号：18位（末位可为X/x）或15位</li>
 * </ul>
 *
 * <p>脱敏规则：
 * <ul>
 *   <li>银行卡号：保留前4后4，如 {@code 6222**********1234}</li>
 *   <li>手机号：保留前3后4（+86前缀保留），如 {@code +86138****5678}</li>
 *   <li>邮箱：保留本地部分首字符，如 {@code z***@example.com}</li>
 *   <li>身份证号：18位保留前6后4，15位保留前6后3</li>
 * </ul>
 *
 * @author Diego
 * @since 2026
 */
public final class SensitiveDataMasker {

    private SensitiveDataMasker() {
    }

    /** 敏感信息类型 */
    public enum MaskType {
        BANK_CARD,
        PHONE,
        EMAIL,
        ID_CARD
    }

    // 手机号：可选 +86/86 前缀（允许一个 - 或空格分隔），主体为 1[3-9] 开头的11位数字
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("(?<!\\d)(\\+?86[- ]?)?(1[3-9]\\d{9})(?!\\d)");

    // 邮箱：本地部分@域名
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    // 身份证号：18位（末位可为X/x）或15位；前后不能再跟数字或X，防止长串内误匹配
    private static final Pattern ID_CARD_PATTERN =
            Pattern.compile("(?<![\\dXx])(\\d{17}[\\dXx]|\\d{15})(?![\\dXx])");

    // 银行卡号：13~19位纯数字
    private static final Pattern BANK_CARD_PATTERN =
            Pattern.compile("(?<!\\d)\\d{13,19}(?!\\d)");

    /**
     * 脱敏文本中所有指定类型的敏感信息
     *
     * @param text 原始文本，可为 null
     * @param type 敏感信息类型
     * @return 脱敏后的文本；输入为 null 时返回 null
     */
    public static String mask(String text, MaskType type) {
        return switch (type) {
            case BANK_CARD -> maskBankCards(text);
            case PHONE -> maskPhones(text);
            case EMAIL -> maskEmails(text);
            case ID_CARD -> maskIdCards(text);
        };
    }

    /**
     * 脱敏文本中所有支持的敏感信息
     * 匹配顺序：邮箱 → 手机号 → 身份证号 → 银行卡号
     * （身份证号先于银行卡号处理，避免18位纯数字身份证被银行卡规则误吞）
     *
     * @param text 原始文本，可为 null
     * @return 脱敏后的文本；输入为 null 时返回 null
     */
    public static String maskAll(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = maskEmails(text);
        result = maskPhones(result);
        result = maskIdCards(result);
        result = maskBankCards(result);
        return result;
    }

    /**
     * 脱敏文本中的银行卡号（仅按 13~19 位纯数字格式识别，保留前4后4）
     */
    public static String maskBankCards(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return BANK_CARD_PATTERN.matcher(text).replaceAll(mr -> maskKeepEnds(mr.group(), 4, 4));
    }

    /**
     * 脱敏文本中的银行卡号（严格模式：除格式外还要求通过Luhn校验，可过滤不符合校验的误报）
     */
    public static String maskBankCardsStrict(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return BANK_CARD_PATTERN.matcher(text).replaceAll(mr -> {
            String cardNo = mr.group();
            return isValidBankCard(cardNo) ? maskKeepEnds(cardNo, 4, 4) : cardNo;
        });
    }

    /**
     * 脱敏文本中的手机号（保留 +86 前缀、前3位和后4位）
     */
    public static String maskPhones(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return PHONE_PATTERN.matcher(text).replaceAll(mr -> {
            String prefix = mr.group(1) == null ? "" : mr.group(1);
            String number = mr.group(2);
            return prefix + number.substring(0, 3) + "****" + number.substring(7);
        });
    }

    /**
     * 脱敏文本中的邮箱（本地部分仅保留首字符）
     */
    public static String maskEmails(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return EMAIL_PATTERN.matcher(text).replaceAll(mr -> {
            String email = mr.group();
            int atIndex = email.indexOf('@');
            return email.charAt(0) + "***" + email.substring(atIndex);
        });
    }

    /**
     * 脱敏文本中的身份证号（18位保留前6后4，15位保留前6后3）
     */
    public static String maskIdCards(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return ID_CARD_PATTERN.matcher(text).replaceAll(mr -> {
            String id = mr.group(1);
            return id.length() == 18 ? maskKeepEnds(id, 6, 4) : maskKeepEnds(id, 6, 3);
        });
    }

    /**
     * 校验银行卡号是否合法（13~19位纯数字且通过Luhn校验）
     *
     * @param cardNo 卡号（允许包含空格或-分隔符）
     * @return 合法返回 true
     */
    public static boolean isValidBankCard(String cardNo) {
        if (cardNo == null) {
            return false;
        }
        String digits = cardNo.replaceAll("[\\s-]", "");
        if (!digits.matches("\\d{13,19}")) {
            return false;
        }
        return luhnCheck(digits);
    }

    /**
     * Luhn（模10）校验：从右往左，偶数位数字翻倍，翻倍后大于9则减9，所有位之和能被10整除则合法
     */
    private static boolean luhnCheck(String digits) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int n = digits.charAt(i) - '0';
            if (doubleDigit) {
                n *= 2;
                if (n > 9) {
                    n -= 9;
                }
            }
            sum += n;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }

    /**
     * 保留首尾各若干位，中间用等长星号替换
     */
    private static String maskKeepEnds(String value, int head, int tail) {
        if (value.length() <= head + tail) {
            return value;
        }
        return value.substring(0, head)
                + "*".repeat(value.length() - head - tail)
                + value.substring(value.length() - tail);
    }
}
