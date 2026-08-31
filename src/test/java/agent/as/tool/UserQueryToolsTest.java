/*
 * Copyright 2024-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package agent.as.tool;

import agent.common.tool.UserInfoTool;
import agent.common.userinfo.model.UserInfo;
import agent.common.userinfo.service.UserInfoService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * UserQueryTools（AgentScope 适配器）单元测试：验证委托 UserInfoTool 的查询与格式化。
 */
class UserQueryToolsTest {

    private UserQueryTools userQueryTools(UserInfoService service) {
        return new UserQueryTools(new UserInfoTool(service));
    }

    @Test
    void testSearchUsersFound() {
        UserInfo user = new UserInfo();
        user.setId(1L);
        user.setName("张三");
        user.setAge(30);
        user.setGender("男");
        user.setPhone("138****0000");
        user.setEmail("zhangsan@example.com");
        user.setAddress("北京");
        user.setCompany("某公司");
        user.setPosition("经理");

        UserQueryTools tools = userQueryTools(new StubUserInfoService(List.of(user)));
        String result = tools.searchUsers("张三");

        assertTrue(result.contains("找到 1 个匹配的用户"));
        assertTrue(result.contains("张三"));
    }

    @Test
    void testSearchUsersNotFound() {
        UserQueryTools tools = userQueryTools(new StubUserInfoService(List.of()));
        String result = tools.searchUsers("不存在的人");

        assertTrue(result.contains("未找到匹配的用户"));
    }

    /** UserInfoService 桩实现：smartSearch 返回固定数据，其余方法返回空。 */
    private record StubUserInfoService(List<UserInfo> users) implements UserInfoService {

        @Override
        public List<UserInfo> smartSearch(String query) {
            return users;
        }

        @Override
        public List<UserInfo> getAllCustomers() {
            return users;
        }

        @Override
        public UserInfo getCustomerById(Long id) {
            return null;
        }

        @Override
        public List<UserInfo> getCustomersByName(String name) {
            return List.of();
        }

        @Override
        public List<UserInfo> getCustomersByPinyin(String pinyin) {
            return List.of();
        }

        @Override
        public List<UserInfo> getCustomersByPinyinInitial(String pinyinInitial) {
            return List.of();
        }

        @Override
        public List<UserInfo> searchByPinyinFuzzy(String keyword) {
            return List.of();
        }

        @Override
        public List<UserInfo> searchByNameFuzzy(String keyword) {
            return List.of();
        }

        @Override
        public int getCustomerCount() {
            return users.size();
        }
    }
}
