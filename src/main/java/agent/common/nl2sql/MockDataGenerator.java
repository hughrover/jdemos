package agent.common.nl2sql;

import agent.common.userinfo.matcher.PinyinMatcher;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * nl2sql 演示库 Mock 数据生成器。
 * 全程序化生成客户与保单 mock 数据（不依赖任何 JSON 种子文件），
 * 在 SQLite 中建 customer / policy / claim / benefit_payment 四张表并灌入数据。
 * 全部随机数使用固定种子，保证生成结果可重复。
 */
public class MockDataGenerator {

    public static final String DEFAULT_DB_PATH = "data/nl2sql_demo.db";

    private static final String SCHEMA_RESOURCE = "/nl2sql/schema.sql";

    private static final int CUSTOMER_COUNT = 1000;
    private static final int POLICY_COUNT = 2023;

    private static final Random RANDOM = new Random(42);

    private static final String[] SURNAMES = {
            "张", "王", "李", "赵", "陈", "刘", "杨", "黄", "周", "吴",
            "徐", "孙", "马", "朱", "胡", "郭", "何", "林", "罗", "郑",
            "梁", "谢", "宋", "唐", "许", "韩", "冯", "邓", "曹", "彭",
            "沈", "陶", "姚", "董", "袁", "潘", "蒋", "蔡", "余", "杜"
    };
    private static final String[] GIVEN_NAMES = {
            "伟", "芳", "娜", "敏", "静", "磊", "军", "洋", "勇", "艳",
            "杰", "娟", "涛", "明", "超", "秀英", "霞", "平", "刚", "桂英",
            "国庆", "建军", "志强", "雅静", "子轩", "雨桐", "欣怡", "浩然", "梓萱", "一诺",
            "思远", "嘉琪", "晨曦", "云飞", "晓东", "丽华", "慧敏", "文博", "晓燕", "国华"
    };
    private static final String[] CITIES = {
            "北京市", "上海市", "广州市", "深圳市", "杭州市", "南京市", "成都市", "武汉市", "西安市", "长春市"
    };
    private static final String[] DISTRICTS = {
            "朝阳区", "海淀区", "西城区", "东城区", "玄武区", "武侯区", "武昌区", "雁塔区", "南山区", "西湖区"
    };
    private static final String[] COMPANIES = {
            "美团", "携程", "阿里巴巴", "腾讯", "百度", "京东", "字节跳动", "华为", "小米", "网易",
            "滴滴出行", "顺丰速运", "中国移动", "中国银行", "中国平安", "海尔集团", "格力电器", "比亚迪", "联想", "中兴通讯"
    };
    private static final String[] POSITIONS = {
            "人力资源经理", "行政经理", "软件工程师", "产品经理", "财务主管", "销售经理", "市场专员", "运营总监",
            "数据分析师", "客户经理", "设计师", "测试工程师", "架构师", "项目经理", "客服主管", "法务顾问"
    };
    private static final String[] EMAIL_DOMAINS = {"qq.com", "126.com", "163.com", "sina.com", "gmail.com"};

    private static final String[] INSURANCE_TYPES = {
            "人寿保险", "健康保险", "养老保险", "医疗保险", "意外伤害保险",
            "投资连结保险", "教育保险", "旅行保险", "财产保险", "车险"
    };
    private static final String[] POLICY_STATUSES = {"有效", "已过期"};

    private static final int[] PAYMENT_YEARS = {5, 10, 15, 20, 30};
    private static final String[] PAYMENT_FREQUENCIES = {"年交", "月交", "季交"};
    private static final String[] INCIDENT_TYPES = {"疾病住院", "重疾", "意外医疗", "身故"};
    private static final String[] CLAIM_STATUSES = {"已赔付", "待审核", "待补资料", "待打款"};
    private static final String[] BENEFIT_TYPES = {"教育金", "养老金", "生存金", "满期金", "分红"};
    private static final String[] RECEIVE_METHODS = {"自动转账", "柜台领取"};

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

        List<CustomerSeed> customers = generateCustomers();
        List<PolicySeed> policies = generatePolicies(customers);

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

    // ---------- 数据生成 ----------

    /** 客户种子记录 */
    private record CustomerSeed(int id, String name, String idCard, int age, String gender,
                                String phone, String email, String address, String occupation, String company) {}

    /** 保单种子记录 */
    private record PolicySeed(String policyId, int policyholderId, String policyholderName, String insuredName,
                              String insuranceType, double premium, int paymentYears, String paymentFrequency,
                              double sumInsured, LocalDate startDate, LocalDate endDate, String status) {}

    private static List<CustomerSeed> generateCustomers() {
        List<CustomerSeed> customers = new ArrayList<>(CUSTOMER_COUNT);
        for (int id = 1; id <= CUSTOMER_COUNT; id++) {
            String name = SURNAMES[RANDOM.nextInt(SURNAMES.length)]
                    + GIVEN_NAMES[RANDOM.nextInt(GIVEN_NAMES.length)];
            int age = 18 + RANDOM.nextInt(48);
            String gender = RANDOM.nextBoolean() ? "男" : "女";
            String phone = "1" + (3 + RANDOM.nextInt(7)) + String.format("%09d", RANDOM.nextInt(1_000_000_000));
            String email = PinyinMatcher.getPinyin(name).toLowerCase() + id + "@"
                    + EMAIL_DOMAINS[RANDOM.nextInt(EMAIL_DOMAINS.length)];
            String address = CITIES[RANDOM.nextInt(CITIES.length)]
                    + DISTRICTS[RANDOM.nextInt(DISTRICTS.length)]
                    + "街道" + (1 + RANDOM.nextInt(200)) + "号";
            customers.add(new CustomerSeed(id, name, mockIdCard(), age, gender, phone, email, address,
                    POSITIONS[RANDOM.nextInt(POSITIONS.length)],
                    COMPANIES[RANDOM.nextInt(COMPANIES.length)]));
        }
        return customers;
    }

    private static List<PolicySeed> generatePolicies(List<CustomerSeed> customers) {
        List<PolicySeed> policies = new ArrayList<>(POLICY_COUNT);
        for (int i = 1; i <= POLICY_COUNT; i++) {
            CustomerSeed holder = customers.get(RANDOM.nextInt(customers.size()));
            double premium = round2(2000 + RANDOM.nextDouble() * 98000);
            double sumInsured = round2(premium * (10 + RANDOM.nextDouble() * 20));
            int paymentYears = PAYMENT_YEARS[RANDOM.nextInt(PAYMENT_YEARS.length)];
            LocalDate startDate = LocalDate.of(2015, 1, 1).plusDays(RANDOM.nextInt(4000));
            LocalDate endDate = startDate.plusYears(paymentYears);
            policies.add(new PolicySeed(
                    String.format("P%06d", i),
                    holder.id(),
                    holder.name(),
                    holder.name() + "的家属",
                    INSURANCE_TYPES[RANDOM.nextInt(INSURANCE_TYPES.length)],
                    premium,
                    paymentYears,
                    PAYMENT_FREQUENCIES[RANDOM.nextInt(PAYMENT_FREQUENCIES.length)],
                    sumInsured,
                    startDate,
                    endDate,
                    POLICY_STATUSES[RANDOM.nextInt(POLICY_STATUSES.length)]));
        }
        return policies;
    }

    // ---------- 数据灌库 ----------

    private static void insertCustomers(Connection conn, List<CustomerSeed> customers) throws Exception {
        String sql = "INSERT INTO customer(id, name, id_card, age, gender, phone, email, address, occupation, company)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (CustomerSeed c : customers) {
                ps.setInt(1, c.id());
                ps.setString(2, c.name());
                ps.setString(3, c.idCard());
                ps.setInt(4, c.age());
                ps.setString(5, c.gender());
                ps.setString(6, c.phone());
                ps.setString(7, c.email());
                ps.setString(8, c.address());
                ps.setString(9, c.occupation());
                ps.setString(10, c.company());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void insertPolicies(Connection conn, List<PolicySeed> policies) throws Exception {
        String sql = "INSERT INTO policy(policy_id, policyholder_id, insured_name, beneficiary_name,"
                + " insurance_type, premium, payment_years, payment_frequency, sum_insured, start_date, end_date, status)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (PolicySeed p : policies) {
                ps.setString(1, p.policyId());
                ps.setInt(2, p.policyholderId());
                ps.setString(3, p.insuredName());
                ps.setString(4, p.policyholderName() + "家属");
                ps.setString(5, p.insuranceType());
                ps.setDouble(6, p.premium());
                ps.setInt(7, p.paymentYears());
                ps.setString(8, p.paymentFrequency());
                ps.setDouble(9, p.sumInsured());
                ps.setString(10, p.startDate().toString());
                ps.setString(11, p.endDate().toString());
                ps.setString(12, p.status());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void insertClaims(Connection conn, List<PolicySeed> policies) throws Exception {
        String sql = "INSERT INTO claim(claim_id, policy_id, report_date, incident_type,"
                + " report_amount, paid_amount, pay_date, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        int claimSeq = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (PolicySeed p : policies) {
                // 约 30% 的保单产生 1-3 条理赔
                if (RANDOM.nextDouble() >= 0.3) {
                    continue;
                }
                int claimCount = 1 + RANDOM.nextInt(3);
                for (int i = 0; i < claimCount; i++) {
                    String status = CLAIM_STATUSES[RANDOM.nextInt(CLAIM_STATUSES.length)];
                    LocalDate reportDate = p.startDate().plusDays(RANDOM.nextInt(366));
                    double reportAmount = round2(p.sumInsured() * (0.01 + RANDOM.nextDouble() * 0.29));
                    boolean paid = "已赔付".equals(status);

                    ps.setString(1, String.format("C%06d", ++claimSeq));
                    ps.setString(2, p.policyId());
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

    private static void insertBenefitPayments(Connection conn, List<PolicySeed> policies) throws Exception {
        String sql = "INSERT INTO benefit_payment(id, policy_id, benefit_type, pay_date, amount, receive_method)"
                + " VALUES (?, ?, ?, ?, ?, ?)";
        int seq = 0;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (PolicySeed p : policies) {
                if (!p.insuranceType().contains("年金") && !p.insuranceType().contains("教育")
                        && !p.insuranceType().contains("养老")) {
                    continue;
                }
                int count = 1 + RANDOM.nextInt(5);
                for (int i = 0; i < count; i++) {
                    ps.setInt(1, ++seq);
                    ps.setString(2, p.policyId());
                    ps.setString(3, BENEFIT_TYPES[RANDOM.nextInt(BENEFIT_TYPES.length)]);
                    ps.setString(4, p.startDate().plusDays(RANDOM.nextInt(366)).toString());
                    ps.setDouble(5, round2(p.premium() * (0.05 + RANDOM.nextDouble() * 0.15)));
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
