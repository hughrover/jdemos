package agent.demo.agent.tools.nl;

import agent.demo.agent.tools.sql.SqlAstTool;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.function.Function;

/**
 * 自然语言转SQL工具
 * 解析自然语言输入，识别AND/OR等查询关系，转换为SQL并输出AST
 */
public class NlToSqlTool implements Function<NlToSqlTool.Request, NlToSqlTool.Response> {

    public static final String DESCRIPTION = """
            自然语言转SQL查询工具。解析用户输入的自然语言查询条件，识别AND/OR等逻辑关系，
            将其转换为指定数据表的查询SQL，并输出WHERE条件部分的抽象语法树(AST)。
            支持中文字段名映射，如'年龄'映射为'age'，'城市'映射为'city'等。
            支持的表：users/customer(客户)、policy(保单)、claim(理赔)、benefit_payment(给付)。
            """;

    // 逻辑关系词映射
    private static final Map<String, String> LOGICAL_OPERATORS = Map.ofEntries(
        Map.entry("且", "AND"),
        Map.entry("并且", "AND"),
        Map.entry("和", "AND"),
        Map.entry("而且", "AND"),
        Map.entry("同时", "AND"),
        Map.entry("或", "OR"),
        Map.entry("或者", "OR"),
        Map.entry("还是", "OR")
    );

    // 比较运算符映射（按长度降序排列，优先匹配更长的运算符）
    private static final Map<String, String> COMPARISON_OPERATORS = Map.ofEntries(
        Map.entry("大于等于", ">="),
        Map.entry("小于等于", "<="),
        Map.entry("不等于", "!="),
        Map.entry("大于", ">"),
        Map.entry("超过", ">"),
        Map.entry("高于", ">"),
        Map.entry("至少", ">="),
        Map.entry("不少于", ">="),
        Map.entry("小于", "<"),
        Map.entry("低于", "<"),
        Map.entry("至多", "<="),
        Map.entry("不超过", "<="),
        Map.entry("等于", "="),
        Map.entry("是", "="),
        Map.entry("为", "="),
        Map.entry("不是", "!=")
    );

    // 默认表（向后兼容：未指定表时按 users 处理）
    public static final String DEFAULT_TABLE = "users";

    // 用户/客户表字段名映射（中文 -> 英文）
    private static final Map<String, String> USER_FIELD_MAPPING = Map.ofEntries(
        Map.entry("年龄", "age"),
        Map.entry("岁数", "age"),
        Map.entry("城市", "city"),
        Map.entry("所在城市", "city"),
        Map.entry("职业", "occupation"),
        Map.entry("工作", "occupation"),
        Map.entry("职位", "occupation"),
        Map.entry("性别", "gender"),
        Map.entry("状态", "status"),
        Map.entry("电话", "phone"),
        Map.entry("手机", "phone"),
        Map.entry("邮箱", "email"),
        Map.entry("公司", "company"),
        Map.entry("单位", "company"),
        Map.entry("地址", "address"),
        Map.entry("姓名", "name"),
        Map.entry("名字", "name"),
        Map.entry("证件号", "id_card")
    );

    // 按表的字段名映射（表名 -> (中文 -> 英文)），表名即白名单，防止SQL注入
    private static final Map<String, Map<String, String>> TABLE_FIELD_MAPPINGS = Map.of(
        "users", USER_FIELD_MAPPING,
        "customer", USER_FIELD_MAPPING,
        "policy", Map.ofEntries(
            Map.entry("保单号", "policy_id"),
            Map.entry("险种", "insurance_type"),
            Map.entry("险种类型", "insurance_type"),
            Map.entry("保费", "premium"),
            Map.entry("保额", "sum_insured"),
            Map.entry("缴费年期", "payment_years"),
            Map.entry("缴费频次", "payment_frequency"),
            Map.entry("生效日", "start_date"),
            Map.entry("满期日", "end_date"),
            Map.entry("状态", "status"),
            Map.entry("投保人", "policyholder_id"),
            Map.entry("被保人", "insured_name"),
            Map.entry("受益人", "beneficiary_name")
        ),
        "claim", Map.ofEntries(
            Map.entry("报案时间", "report_date"),
            Map.entry("出险类型", "incident_type"),
            Map.entry("报案金额", "report_amount"),
            Map.entry("赔付金额", "paid_amount"),
            Map.entry("赔付日期", "pay_date"),
            Map.entry("状态", "status"),
            Map.entry("保单号", "policy_id")
        ),
        "benefit_payment", Map.ofEntries(
            Map.entry("给付类型", "benefit_type"),
            Map.entry("给付时间", "pay_date"),
            Map.entry("给付金额", "amount"),
            Map.entry("领取方式", "receive_method"),
            Map.entry("保单号", "policy_id")
        )
    );

    // 数值匹配模式
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d+");

    // 引号字符串匹配模式
    private static final Pattern QUOTED_STRING_PATTERN = Pattern.compile("['\"]([^'\"]*)['\"]|([\\u4e00-\\u9fa5a-zA-Z]+)");

    private final SqlAstTool sqlAstTool = new SqlAstTool();

    @Override
    public Response apply(Request request) {
        String input = request.input();
        if (input == null || input.trim().isEmpty()) {
            return new Response(false, "查询条件不能为空", input, null, null, null, null);
        }

        // 表名白名单校验（只能是已注册的表），防止SQL注入
        String table = request.table() == null ? DEFAULT_TABLE : request.table().trim();
        Map<String, String> fieldMapping = TABLE_FIELD_MAPPINGS.get(table);
        if (fieldMapping == null) {
            return new Response(false, "不支持的表: " + table + "，支持的表: " + TABLE_FIELD_MAPPINGS.keySet(),
                    input, null, null, null, null);
        }

        try {
            // 第一步：解析自然语言
            List<QueryCondition> conditions = parseNaturalLanguage(input, fieldMapping);

            if (conditions.isEmpty()) {
                return new Response(false, "无法识别查询条件，请提供更明确的描述", input, null, null, null, null);
            }

            // 第二步：生成SQL
            String sql = generateSql(conditions, table);

            // 第三步：生成WHERE条件
            String whereCondition = generateWhereCondition(conditions);

            // 第四步：调用SQL解析工具获取AST
            SqlAstTool.SqlRequest sqlRequest = new SqlAstTool.SqlRequest(sql);
            SqlAstTool.SqlResponse sqlResponse = sqlAstTool.apply(sqlRequest);

            String whereAst = null;
            Map<String, Object> whereAstJson = null;
            if (sqlResponse.success()) {
                whereAst = sqlResponse.whereAst();
                whereAstJson = sqlResponse.whereAstJson();
            }

            return new Response(true, "解析成功", input, sql, whereCondition, whereAst, whereAstJson);

        } catch (Exception e) {
            return new Response(false, "解析异常: " + e.getMessage(), input, null, null, null, null);
        }
    }

    /**
     * 解析自然语言输入
     */
    private List<QueryCondition> parseNaturalLanguage(String input, Map<String, String> fieldMapping) {
        List<QueryCondition> conditions = new ArrayList<>();
        String remaining = input.trim();

        // 首先按逻辑运算符分割
        List<String> parts = splitByLogicalOperators(remaining);

        String pendingLogicalOp = null;

        for (String part : parts) {
            String partStr = part.trim();

            // 检查是否是逻辑运算符
            if (LOGICAL_OPERATORS.containsKey(partStr)) {
                pendingLogicalOp = LOGICAL_OPERATORS.get(partStr);
                continue;
            }

            // 解析单个条件
            QueryCondition condition = parseSingleCondition(partStr, pendingLogicalOp, fieldMapping);
            if (condition != null) {
                conditions.add(condition);
                pendingLogicalOp = null; // 重置逻辑运算符
            }
        }

        return conditions;
    }

    /**
     * 按逻辑运算符分割输入
     */
    private List<String> splitByLogicalOperators(String input) {
        List<String> parts = new ArrayList<>();
        String remaining = input;

        while (!remaining.isEmpty()) {
            int earliestPos = remaining.length();
            String foundOp = null;

            // 查找最早出现的逻辑运算符
            for (String op : LOGICAL_OPERATORS.keySet()) {
                int pos = remaining.indexOf(op);
                if (pos != -1 && pos < earliestPos) {
                    earliestPos = pos;
                    foundOp = op;
                }
            }

            if (foundOp == null) {
                // 没有找到更多逻辑运算符
                if (!remaining.trim().isEmpty()) {
                    parts.add(remaining.trim());
                }
                break;
            }

            // 添加运算符前的部分
            if (earliestPos > 0) {
                String before = remaining.substring(0, earliestPos).trim();
                if (!before.isEmpty()) {
                    parts.add(before);
                }
            }

            // 添加运算符
            parts.add(foundOp);

            // 继续处理剩余部分
            remaining = remaining.substring(earliestPos + foundOp.length()).trim();
        }

        return parts;
    }

    /**
     * 解析单个条件
     */
    private QueryCondition parseSingleCondition(String conditionStr, String logicalOp, Map<String, String> fieldMapping) {
        if (conditionStr.isEmpty()) {
            return null;
        }

        // 查找比较运算符（优先查找更长的运算符）
        String operator = null;
        String operatorSymbol = null;
        int maxOpLength = 0;

        for (Map.Entry<String, String> entry : COMPARISON_OPERATORS.entrySet()) {
            String opKey = entry.getKey();
            if (conditionStr.contains(opKey) && opKey.length() > maxOpLength) {
                operator = opKey;
                operatorSymbol = entry.getValue();
                maxOpLength = opKey.length();
            }
        }

        if (operator == null) {
            return null;
        }

        // 分割字段和值
        int opIndex = conditionStr.indexOf(operator);
        String fieldPart = conditionStr.substring(0, opIndex).trim();
        String valuePart = conditionStr.substring(opIndex + operator.length()).trim();

        // 映射字段名
        String fieldName = mapFieldName(fieldPart, fieldMapping);
        if (fieldName == null) {
            return null;
        }

        // 提取值
        Object value = extractValue(valuePart);

        return new QueryCondition(fieldName, operatorSymbol, value, logicalOp);
    }

    /**
     * 映射字段名（使用当前表的映射）
     */
    private String mapFieldName(String chineseFieldName, Map<String, String> fieldMapping) {
        // 直接匹配
        if (fieldMapping.containsKey(chineseFieldName)) {
            return fieldMapping.get(chineseFieldName);
        }

        // 模糊匹配
        for (Map.Entry<String, String> entry : fieldMapping.entrySet()) {
            if (chineseFieldName.contains(entry.getKey())) {
                return entry.getValue();
            }
        }

        return null;
    }

    /**
     * 提取值
     */
    private Object extractValue(String valueStr) {
        if (valueStr.isEmpty()) {
            return null;
        }

        // 尝试提取数字
        Matcher numberMatcher = NUMBER_PATTERN.matcher(valueStr);
        if (numberMatcher.find()) {
            String numberStr = numberMatcher.group();
            try {
                return Long.parseLong(numberStr);
            } catch (NumberFormatException e) {
                try {
                    return Double.parseDouble(numberStr);
                } catch (NumberFormatException e2) {
                    // 不是数字，继续
                }
            }
        }

        // 提取字符串值（去掉引号）
        Matcher quotedMatcher = QUOTED_STRING_PATTERN.matcher(valueStr);
        if (quotedMatcher.find()) {
            return quotedMatcher.group(1) != null ? quotedMatcher.group(1) : quotedMatcher.group(2);
        }

        return valueStr;
    }

    /**
     * 生成SQL
     */
    private String generateSql(List<QueryCondition> conditions, String table) {
        StringBuilder sql = new StringBuilder("SELECT * FROM ").append(table).append(" WHERE ");
        sql.append(generateWhereCondition(conditions));
        return sql.toString();
    }

    /**
     * 生成WHERE条件
     */
    private String generateWhereCondition(List<QueryCondition> conditions) {
        if (conditions.isEmpty()) {
            return "";
        }

        StringBuilder where = new StringBuilder();

        for (int i = 0; i < conditions.size(); i++) {
            QueryCondition condition = conditions.get(i);

            // 添加逻辑运算符（第一个条件不需要）
            if (i > 0 && condition.logicalOp() != null) {
                where.append(" ").append(condition.logicalOp()).append(" ");
            }

            // 添加条件表达式
            where.append(condition.field())
                 .append(" ")
                 .append(condition.operator())
                 .append(" ");

            // 根据值类型添加引号
            if (condition.value() instanceof String) {
                where.append("'").append(condition.value()).append("'");
            } else {
                where.append(condition.value());
            }
        }

        return where.toString();
    }

    /**
     * 查询条件记录类
     */
    public record QueryCondition(
        String field,
        String operator,
        Object value,
        String logicalOp
    ) {}

    /**
     * 请求记录类
     * table 为目标表名（users/customer/policy/claim/benefit_payment），缺省为 users
     */
    public record Request(String input, String table) {
        public Request(String input) {
            this(input, DEFAULT_TABLE);
        }
    }

    /**
     * 响应记录类
     */
    public record Response(
        boolean success,
        String message,
        String originalInput,
        String generatedSql,
        String whereCondition,
        String whereAst,
        Map<String, Object> whereAstJson
    ) {}
}
