package agent.demo.nl2sql;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Random;

/**
 * nl2sql 演示库 Mock 数据生成器。
 * 读取 data/customers.json 与 data/insurance_policies.json 作为种子，
 * 在 SQLite 中建 customer / policy / claim / benefit_payment 四张表并灌入数据。
 * 全部随机数使用固定种子，保证生成结果可重复。
 */
public class MockDataGenerator {

    public static final String DEFAULT_DB_PATH = "data/nl2sql_demo.db";

    private static final Path CUSTOMERS_JSON = Path.of("data/customers.json");
    private static final Path POLICIES_JSON = Path.of("data/insurance_policies.json");
    private static final String SCHEMA_RESOURCE = "/nl2sql/schema.sql";

    private static final Random RANDOM = new Random(42);

    private static final int[] PAYMENT_YEARS = {5, 10, 15, 20, 30};
    private static final String[] PAYMENT_FREQUENCIES = {"年交", "月交", "季交"};
    private static final String[] INCIDENT_TYPES = {"疾病住院", "重疾", "意外医疗", "身故"};
    private static final String[] CLAIM_STATUSES = {"已赔付", "待审核", "待补资料", "待打款"};
    private static final String[] BENEFIT_TYPES = {"教育金", "养老金", "生存金", "满期金", "分红"};
    private static final String[] RECEIVE_METHODS = {"自动转账", "柜台领取"};

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        Path dbPath = Path.of(DEFAULT_DB_PATH);
        generate(dbPath);
        System.out.println("Mock 数据生成完成: " + dbPath.toAbsolutePath());
    }

    /**
     * 在指定路径生成 SQLite 演示库（已存在则删除重建）。
     */
    public static void generate(Path dbPath) throws Exception {
        Files.deleteIfExists(dbPath);
        if (dbPath.getParent() != null) {
            Files.createDirectories(dbPath.getParent());
        }

        JsonNode customers = MAPPER.readTree(CUSTOMERS_JSON.toFile());
        JsonNode policies = MAPPER.readTree(POLICIES_JSON.toFile());

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath)) {
            conn.setAutoCommit(false);
            createSchema(conn);
            insertCustomers(conn, customers);
            insertPolicies(conn, policies);
            insertClaims(conn, policies);
            insertBenefitPayments(conn, policies);
            conn.commit();
        }
    }

    private static void createSchema(Connection conn) throws Exception {
        String schema;
        try (InputStream in = MockDataGenerator.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("找不到建表脚本: " + SCHEMA_RESOURCE);
            }
            schema = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (Statement stmt = conn.createStatement()) {
            for (String sql : schema.split(";")) {
                if (!sql.trim().isEmpty()) {
                    stmt.execute(sql);
                }
            }
        }
    }

    private static void insertCustomers(Connection conn, JsonNode customers) throws Exception {
        String sql = "INSERT INTO customer(id, name, id_card, age, gender, phone, email, address, occupation, company)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (JsonNode c : customers) {
                ps.setInt(1, c.get("id").asInt());
                ps.setString(2, c.get("name").asText());
                ps.setString(3, mockIdCard());
                ps.setInt(4, c.get("age").asInt());
                ps.setString(5, c.get("gender").asText());
                ps.setString(6, c.get("phone").asText());
                ps.setString(7, c.get("email").asText());
                ps.setString(8, c.get("address").asText());
                ps.setString(9, c.get("position").asText());
                ps.setString(10, c.get("company").asText());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void insertPolicies(Connection conn, JsonNode policies) throws Exception {
        String sql = "INSERT INTO policy(policy_id, policyholder_id, insured_name, beneficiary_name,"
                + " insurance_type, premium, payment_years, payment_frequency, sum_insured, start_date, end_date, status)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (JsonNode p : policies) {
                ps.setString(1, p.get("policyId").asText());
                ps.setInt(2, p.get("policyholderId").asInt());
                ps.setString(3, p.get("insuredName").asText());
                ps.setString(4, p.get("policyholderName").asText() + "家属");
                ps.setString(5, p.get("insuranceType").asText());
                ps.setDouble(6, p.get("premium").asDouble());
                ps.setInt(7, PAYMENT_YEARS[RANDOM.nextInt(PAYMENT_YEARS.length)]);
                ps.setString(8, PAYMENT_FREQUENCIES[RANDOM.nextInt(PAYMENT_FREQUENCIES.length)]);
                ps.setDouble(9, p.get("sumInsured").asDouble());
                ps.setString(10, p.get("startDate").asText());
                ps.setString(11, p.get("endDate").asText());
                ps.setString(12, p.get("status").asText());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void insertClaims(Connection conn, JsonNode policies) throws Exception {
        String sql = "INSERT INTO claim(claim_id, policy_id, report_date, incident_type,"
                + " report_amount, paid_amount, pay_date, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        int claimSeq = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (JsonNode p : policies) {
                // 约 30% 的保单产生 1-3 条理赔
                if (RANDOM.nextDouble() >= 0.3) {
                    continue;
                }
                double sumInsured = p.get("sumInsured").asDouble();
                LocalDate startDate = LocalDate.parse(p.get("startDate").asText());
                int claimCount = 1 + RANDOM.nextInt(3);
                for (int i = 0; i < claimCount; i++) {
                    String status = CLAIM_STATUSES[RANDOM.nextInt(CLAIM_STATUSES.length)];
                    LocalDate reportDate = startDate.plusDays(RANDOM.nextInt(366));
                    double reportAmount = round2(sumInsured * (0.01 + RANDOM.nextDouble() * 0.29));
                    boolean paid = "已赔付".equals(status);

                    ps.setString(1, String.format("C%06d", ++claimSeq));
                    ps.setString(2, p.get("policyId").asText());
                    ps.setString(3, reportDate.toString());
                    ps.setString(4, INCIDENT_TYPES[RANDOM.nextInt(INCIDENT_TYPES.length)]);
                    ps.setDouble(5, reportAmount);
                    ps.setDouble(6, paid ? round2(reportAmount * (0.5 + RANDOM.nextDouble() * 0.5)) : 0.0);
                    if (paid) {
                        ps.setString(7, reportDate.plusDays(1 + RANDOM.nextInt(30)).toString());
                    } else {
                        ps.setNull(7, java.sql.Types.VARCHAR);
                    }
                    ps.setString(8, status);
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    private static void insertBenefitPayments(Connection conn, JsonNode policies) throws Exception {
        String sql = "INSERT INTO benefit_payment(id, policy_id, benefit_type, pay_date, amount, receive_method)"
                + " VALUES (?, ?, ?, ?, ?, ?)";
        int seq = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (JsonNode p : policies) {
                String insuranceType = p.get("insuranceType").asText();
                if (!insuranceType.contains("年金") && !insuranceType.contains("教育")) {
                    continue;
                }
                double premium = p.get("premium").asDouble();
                LocalDate startDate = LocalDate.parse(p.get("startDate").asText());
                int count = 1 + RANDOM.nextInt(5);
                for (int i = 0; i < count; i++) {
                    ps.setInt(1, ++seq);
                    ps.setString(2, p.get("policyId").asText());
                    ps.setString(3, BENEFIT_TYPES[RANDOM.nextInt(BENEFIT_TYPES.length)]);
                    ps.setString(4, startDate.plusDays(RANDOM.nextInt(366)).toString());
                    ps.setDouble(5, round2(premium * (0.05 + RANDOM.nextDouble() * 0.15)));
                    ps.setString(6, RECEIVE_METHODS[RANDOM.nextInt(RECEIVE_METHODS.length)]);
                    ps.addBatch();
                }
            }
            ps.executeBatch();
        }
    }

    /**
     * 生成 mock 的 18 位证件号（6 位地区码 + 8 位出生日期 + 3 位顺序码 + 1 位校验位）。
     */
    private static String mockIdCard() {
        int year = 1950 + RANDOM.nextInt(55);
        int month = 1 + RANDOM.nextInt(12);
        int day = 1 + RANDOM.nextInt(28);
        int seq = RANDOM.nextInt(1000);
        int check = RANDOM.nextInt(10);
        return String.format("110101%04d%02d%02d%03d%d", year, month, day, seq, check);
    }

    private static double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
