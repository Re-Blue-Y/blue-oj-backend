package com.blue.blueojbackend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.blue.blueojbackend.domain.dto.*;
import com.blue.blueojbackend.domain.entity.User;
import com.blue.blueojbackend.domain.vo.PageResultVO;
import com.blue.blueojbackend.domain.vo.UserLoginVO;
import com.blue.blueojbackend.domain.vo.UserVO;

public interface UserService extends IService<User> {
    UserVO register(UserRegisterRequest userRegisterRequest);
    UserLoginVO login(UserLoginRequest userLoginRequest);
    UserVO getCurrentUserInfo(Long userId);

    UserVO updateUserProfile(UserProfileRequest userProfileRequest);

    UserVO addUser(UserRequest userRequest);

    Boolean deleteUser(Long userId);

    UserVO updateUser(UserRequest userRequest, Long id);

    UserVO getUserInfo(Long id);

    PageResultVO<UserVO> pageListUser(UserPageRequest userPageRequest);
}
