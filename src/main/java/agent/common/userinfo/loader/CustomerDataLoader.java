package agent.common.userinfo.loader;

import agent.common.nl2sql.MockDataGenerator;
import agent.common.userinfo.model.UserInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * 客户数据加载器
 * 负责从 SQLite 演示库（data/nl2sql_demo.db）的 customer 表读取客户信息并加载到内存。
 * 库文件不存在时先调用 MockDataGenerator 生成（JSON 仅作为一次性建库种子，非运行时数据源）。
 */
public class CustomerDataLoader {

    private static final String DB_PATH = MockDataGenerator.DEFAULT_DB_PATH;

    private List<UserInfo> customers;

    /**
     * 加载客户数据
     */
    public void load() throws IOException {
        Path dbPath = Path.of(DB_PATH);
        if (!Files.exists(dbPath)) {
            System.out.println("SQLite 演示库不存在，正在生成: " + DB_PATH);
            try {
                MockDataGenerator.generate(dbPath);
            } catch (Exception e) {
                throw new IOException("生成 SQLite 演示库失败: " + e.getMessage(), e);
            }
        }

        List<UserInfo> result = new ArrayList<>();
        String sql = "SELECT id, name, age, gender, phone, email, address, occupation, company FROM customer";
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                UserInfo user = new UserInfo();
                user.setId(rs.getLong("id"));
                user.setName(rs.getString("name"));
                user.setAge(rs.getInt("age"));
                user.setGender(rs.getString("gender"));
                user.setPhone(rs.getString("phone"));
                user.setEmail(rs.getString("email"));
                user.setAddress(rs.getString("address"));
                // customer 表的 occupation 列对应用户模型的 position 字段
                user.setPosition(rs.getString("occupation"));
                user.setCompany(rs.getString("company"));
                result.add(user);
            }
        } catch (Exception e) {
            throw new IOException("从 SQLite 加载客户数据失败: " + e.getMessage(), e);
        }
        customers = result;
    }

    /**
     * 获取所有客户信息
     */
    public List<UserInfo> getAllCustomers() {
        if (customers == null) {
            try {
                load();
            } catch (IOException e) {
                System.err.println("加载客户数据失败: " + e.getMessage());
                return new ArrayList<>();
            }
        }
        return customers;
    }

    /**
     * 根据ID获取客户信息
     */
    public UserInfo getCustomerById(Long id) {
        return getAllCustomers().stream()
                .filter(customer -> customer.getId().equals(id))
                .findFirst()
                .orElse(null);
    }

    /**
     * 根据姓名获取客户信息（精确匹配）
     */
    public List<UserInfo> getCustomersByName(String name) {
        return getAllCustomers().stream()
                .filter(customer -> customer.getName().equals(name))
                .toList();
    }

    /**
     * 获取客户总数
     */
    public int getCustomerCount() {
        return getAllCustomers().size();
    }

    /**
     * 重新加载数据（支持热更新）
     */
    public void reload() throws IOException {
        customers = null;
        load();
    }
}
