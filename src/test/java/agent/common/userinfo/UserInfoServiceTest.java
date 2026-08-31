package agent.common.userinfo;

import agent.common.userinfo.matcher.PinyinMatcher;
import agent.common.userinfo.model.UserInfo;
import agent.common.userinfo.service.UserInfoService;
import agent.common.userinfo.service.UserInfoServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * UserInfoService单元测试
 */
class UserInfoServiceTest {

    private UserInfoService userInfoService;

    @BeforeEach
    void setUp() {
        userInfoService = new UserInfoServiceImpl();
    }

    @Test
    void testGetAllCustomers() {
        List<UserInfo> customers = userInfoService.getAllCustomers();
        assertNotNull(customers);
        assertEquals(1000, customers.size());
    }

    @Test
    void testGetCustomerById() {
        UserInfo customer = userInfoService.getCustomerById(1L);
        assertNotNull(customer);
        assertEquals(1L, customer.getId());
    }

    @Test
    void testGetCustomerByIdNotFound() {
        UserInfo customer = userInfoService.getCustomerById(9999L);
        assertNull(customer);
    }

    @Test
    void testSmartSearch() {
        // 测试智能搜索（数据驱动：取库中第一个客户，避免依赖具体姓名）
        String name = userInfoService.getAllCustomers().get(0).getName();
        List<UserInfo> results = userInfoService.smartSearch(name);
        assertFalse(results.isEmpty());
        assertTrue(results.stream().anyMatch(u -> u.getName().equals(name)));
    }

    @Test
    void testSmartSearchByPinyin() {
        // 测试拼音搜索
        String name = userInfoService.getAllCustomers().get(0).getName();
        List<UserInfo> results = userInfoService.smartSearch(PinyinMatcher.getPinyin(name));
        assertFalse(results.isEmpty());
    }

    @Test
    void testSmartSearchByInitial() {
        // 测试首字母搜索
        String name = userInfoService.getAllCustomers().get(0).getName();
        List<UserInfo> results = userInfoService.smartSearch(PinyinMatcher.getPinyinInitial(name));
        assertFalse(results.isEmpty());
    }

    @Test
    void testGetCustomerCount() {
        int count = userInfoService.getCustomerCount();
        assertEquals(1000, count);
    }

    @Test
    void testSearchByNameFuzzy() {
        // 测试模糊姓名搜索
        String keyword = userInfoService.getAllCustomers().get(0).getName().substring(0, 1);
        List<UserInfo> results = userInfoService.searchByNameFuzzy(keyword);
        assertFalse(results.isEmpty());
        assertTrue(results.stream().allMatch(u -> u.getName().contains(keyword)));
    }

    @Test
    void testGetCustomersByName() {
        // 测试精确姓名搜索
        List<UserInfo> customers = userInfoService.getAllCustomers();
        if (!customers.isEmpty()) {
            String testName = customers.get(0).getName();
            List<UserInfo> results = userInfoService.getCustomersByName(testName);
            assertFalse(results.isEmpty());
            assertTrue(results.stream().allMatch(u -> u.getName().equals(testName)));
        }
    }
}
