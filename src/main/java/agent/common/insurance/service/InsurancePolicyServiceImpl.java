package agent.common.insurance.service;

import agent.common.insurance.model.InsurancePolicy;
import agent.common.nl2sql.MockDataGenerator;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 保单查询服务实现
 * 数据源为 SQLite 演示库（data/nl2sql_demo.db）的 policy 表，
 * 投保人姓名通过 policyholder_id 关联 customer 表获取。
 */
@Service
public class InsurancePolicyServiceImpl implements InsurancePolicyService {

    private static final String DB_PATH = MockDataGenerator.DEFAULT_DB_PATH;

    private List<InsurancePolicy> policies;

    public InsurancePolicyServiceImpl() {
        loadPolicies();
    }

    /**
     * 加载保单数据
     */
    private void loadPolicies() {
        policies = new ArrayList<>();
        try {
            Path dbPath = Path.of(DB_PATH);
            if (!Files.exists(dbPath)) {
                System.out.println("SQLite 演示库不存在，正在生成: " + DB_PATH);
                MockDataGenerator.generate(dbPath);
            }
            String sql = "SELECT p.policy_id, p.policyholder_id, c.name AS policyholder_name,"
                    + " p.insured_name, p.insurance_type, p.premium, p.sum_insured,"
                    + " p.start_date, p.end_date, p.status"
                    + " FROM policy p LEFT JOIN customer c ON c.id = p.policyholder_id";
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
                 Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    InsurancePolicy policy = new InsurancePolicy();
                    policy.setPolicyId(rs.getString("policy_id"));
                    policy.setPolicyholderId(rs.getLong("policyholder_id"));
                    policy.setPolicyholderName(rs.getString("policyholder_name"));
                    policy.setInsuredName(rs.getString("insured_name"));
                    policy.setInsuranceType(rs.getString("insurance_type"));
                    policy.setPremium(rs.getDouble("premium"));
                    policy.setSumInsured(rs.getDouble("sum_insured"));
                    policy.setStartDate(rs.getString("start_date"));
                    policy.setEndDate(rs.getString("end_date"));
                    policy.setStatus(rs.getString("status"));
                    policies.add(policy);
                }
            }
        } catch (Exception e) {
            System.err.println("加载保单数据失败: " + e.getMessage());
        }
    }

    @Override
    public List<InsurancePolicy> getPoliciesByPolicyholderId(Long policyholderId) {
        return policies.stream()
                .filter(policy -> policy.getPolicyholderId().equals(policyholderId))
                .collect(Collectors.toList());
    }

    @Override
    public int getPolicyCount() {
        return policies.size();
    }
}
