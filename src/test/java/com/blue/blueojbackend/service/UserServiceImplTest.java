package com.blue.blueojbackend.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.blue.blueojbackend.auth.AuthVersionService;
import com.blue.blueojbackend.auth.JwtService;
import com.blue.blueojbackend.common.enums.UserRole;
import com.blue.blueojbackend.domain.dto.UserPageRequest;
import com.blue.blueojbackend.domain.dto.UserRequest;
import com.blue.blueojbackend.domain.entity.User;
import com.blue.blueojbackend.domain.vo.PageResultVO;
import com.blue.blueojbackend.domain.vo.UserVO;
import com.blue.blueojbackend.mapper.UserMapper;
import com.blue.blueojbackend.service.impl.UserServiceImpl;
import com.blue.blueojbackend.utils.PasswordUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private PasswordUtils passwordUtils;

    @Mock
    private JwtService jwtService;

    @Mock
    private AuthVersionService authVersionService;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void pageListUserShouldReturnPageMetadataAndUserVos() {
        User user = new User();
        user.setId(1L);
        user.setUserAccount("blue");
        user.setUserName("Blue");
        user.setUserRole(UserRole.USER.getUserRole());

        when(userMapper.selectPage(
                ArgumentMatchers.<Page<User>>any(),
                ArgumentMatchers.<Wrapper<User>>any()
        ))
                .thenAnswer(invocation -> {
                    Page<User> page = invocation.getArgument(0);
                    page.setTotal(21);
                    page.setRecords(List.of(user));
                    return page;
                });

        UserPageRequest request = new UserPageRequest();
        request.setCurrent(2);
        request.setPageSize(10);
        request.setUserName("Blue");
        request.setSortField("createTime");
        request.setSortOrder("descend");

        PageResultVO<UserVO> result = userService.pageListUser(request);

        assertThat(result.getCurrentPage()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(10);
        assertThat(result.getTotalData()).isEqualTo(21);
        assertThat(result.getData()).singleElement().satisfies(userVO -> {
            assertThat(userVO.getId()).isEqualTo(1L);
            assertThat(userVO.getUserRole()).isEqualTo(UserRole.USER.getRoleCode());
        });
    }

    @Test
    void updateUserRoleShouldInvalidateExistingTokens() {
        User user = new User();
        user.setId(1L);
        user.setUserAccount("blue");
        user.setUserName("Blue");
        user.setUserRole(UserRole.USER.getUserRole());

        when(userMapper.selectById(1L)).thenReturn(user);
        when(userMapper.selectCount(ArgumentMatchers.<Wrapper<User>>any())).thenReturn(0L);
        when(userMapper.updateById(user)).thenReturn(1);

        UserRequest request = new UserRequest();
        request.setUserRole(UserRole.ADMIN.getRoleCode());

        UserVO result = userService.updateUser(request, 1L);

        assertThat(result.getUserRole()).isEqualTo(UserRole.ADMIN.getRoleCode());
        verify(authVersionService).incrementVersion(1L);
    }
}
