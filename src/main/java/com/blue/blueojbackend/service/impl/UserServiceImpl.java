package com.blue.blueojbackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.blue.blueojbackend.auth.*;
import com.blue.blueojbackend.common.enums.ErrorCode;
import com.blue.blueojbackend.common.enums.UserRole;
import com.blue.blueojbackend.constant.CommonConstant;
import com.blue.blueojbackend.domain.dto.*;
import com.blue.blueojbackend.domain.entity.User;
import com.blue.blueojbackend.domain.vo.PageResultVO;
import com.blue.blueojbackend.domain.vo.UserLoginVO;
import com.blue.blueojbackend.domain.vo.UserVO;
import com.blue.blueojbackend.exception.BusinessException;
import com.blue.blueojbackend.exception.ThrowUtils;
import com.blue.blueojbackend.mapper.UserMapper;
import com.blue.blueojbackend.service.UserService;
import com.blue.blueojbackend.utils.PasswordUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final UserMapper userMapper;
    private final PasswordUtils passwordUtils;
    private final JwtService jwtService;
    private final AuthVersionService authVersionService;

    @Override
    public UserVO register(UserRegisterRequest userRegisterRequest) {
        //首先判断当前账号是否已经被注册
        String userAccount = userRegisterRequest.getUserAccount();
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUserAccount, userAccount));
        if (user != null) {
            throw new BusinessException(ErrorCode.USER_ACCOUNT_EXISTS, ErrorCode.USER_ACCOUNT_EXISTS.getMessage());
        }
        //接着判断两次输入的密码是否一致
        String userPassword = userRegisterRequest.getUserPassword();
        String checkPassword = userRegisterRequest.getCheckPassword();
        if (!userPassword.equals(checkPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "两次输入的密码不一致");
        }
        if (!passwordUtils.isEncodingSupported(userPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码编码后不能超过72字节");
        }
        //如果没有被注册，并且密码一致，那么插入到数据库当中
        User registerUser = new User();
        registerUser.setUserAccount(userAccount);
        registerUser.setUserPassword(passwordUtils.encode(userPassword));
        registerUser.setUserRole(UserRole.USER.getUserRole());
        int insert = userMapper.insert(registerUser);
        if (insert != 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "用户注册失败");
        }
        return UserVO.toVO(registerUser);
    }

    @Override
    public UserLoginVO login(UserLoginRequest userLoginRequest) {
        String userAccount = userLoginRequest.getUserAccount();
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUserAccount, userAccount));
        String inputPassword = userLoginRequest.getUserPassword();
        // 账号不存在和密码错误使用相同提示，避免泄露账号是否存在
        if (user == null || !passwordUtils.matches(inputPassword, user.getUserPassword())) {
            throw new BusinessException(ErrorCode.USER_LOGIN_ERROR);
        }
        if (UserRole.BAN.getUserRole().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "账号已被封禁");
        }
        long authVersion = authVersionService.getVersion(user.getId());
        IssuedToken issuedToken = jwtService.issue(user.getId(), user.getUserRole(), authVersion);
        return new UserLoginVO(
                issuedToken.value(),
                "Bearer",
                issuedToken.expiresAt(),
                UserVO.toVO(user)
        );
    }

    @Override
    public UserVO getCurrentUserInfo(Long userId) {
        //判断用户是否存在
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, ErrorCode.NOT_FOUND_ERROR.getMessage());
        }
        if (UserRole.BAN.getUserRole().equals(user.getUserRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "账号已被封禁");
        }
        //如果存在那么直接返回VO
        return UserVO.toVO(user);
    }

    @Override
    public UserVO updateUserProfile(UserProfileRequest userProfileRequest) {
        //获取当前用户
        LoginUser currentUser = UserContext.getRequired();
        String userAvatar = userProfileRequest.getUserAvatar();
        String userName = userProfileRequest.getUserName();
        String userProfile = userProfileRequest.getUserProfile();
        User user = userMapper.selectById(currentUser.userId());
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }
        //直接更新用户简历
        int updatedRow = userMapper.update(null, new LambdaUpdateWrapper<User>()
                .eq(User::getId, currentUser.userId())
                .set(StringUtils.hasText(userAvatar), User::getUserAvatar, userAvatar)
                .set(StringUtils.hasText(userName), User::getUserName, userName)
                .set(StringUtils.hasText(userProfile), User::getUserProfile, userProfile));
        //判断当前更新是否成功
        ThrowUtils.throwIf(updatedRow != 1, ErrorCode.SYSTEM_ERROR);
        //返回VO对象
        UserVO userVO = new UserVO();
        userVO.setId(currentUser.userId());
        userVO.setUserAccount(user.getUserAccount());
        userVO.setUserAvatar(userProfileRequest.getUserAvatar());
        userVO.setUserProfile(userProfileRequest.getUserProfile());
        userVO.setUserName(userProfileRequest.getUserName());
        userVO.setUserRole(UserRole.roleToCode(user.getUserRole()));
        userVO.setUpdateTime(LocalDateTime.now());
        userVO.setCreateTime(user.getCreateTime());
        return userVO;
    }

    @Override
    public UserVO addUser(UserRequest userRequest) {
        String userAccount = trimToNull(userRequest.getUserAccount());
        String userName = trimToNull(userRequest.getUserName());
        String userPassword = userRequest.getUserPassword();
        if (userAccount == null || !StringUtils.hasText(userPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号和密码不能为空");
        }
        if (!passwordUtils.isEncodingSupported(userPassword)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码编码后不能超过72字节");
        }
        if (hasDuplicateUser(userAccount, userName, null)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号或用户名已存在");
        }

        String userRole = userRequest.getUserRole() == null
                ? UserRole.USER.getUserRole()
                : requireUserRole(userRequest.getUserRole());
        User newUser = new User();
        newUser.setUserAccount(userAccount);
        newUser.setUserName(userName);
        newUser.setUserPassword(passwordUtils.encode(userPassword));
        newUser.setUserAvatar(userRequest.getUserAvatar());
        newUser.setUserProfile(userRequest.getUserProfile());
        newUser.setUserRole(userRole);

        int insertRow = userMapper.insert(newUser);
        ThrowUtils.throwIf(insertRow != 1, ErrorCode.OPERATION_ERROR, "新增用户失败");
        return UserVO.toVO(newUser);
    }

    @Override
    @Transactional
    public Boolean deleteUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_USER);
        }
        int delete = userMapper.deleteById(userId);
        if (delete != 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR);
        }
        authVersionService.incrementVersion(userId);
        return Boolean.TRUE;
    }

    @Override
    @Transactional
    public UserVO updateUser(UserRequest userRequest, Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_USER);
        }

        String userAccount = userRequest.getUserAccount() == null
                ? user.getUserAccount()
                : trimToNull(userRequest.getUserAccount());
        String userName = userRequest.getUserName() == null
                ? user.getUserName()
                : trimToNull(userRequest.getUserName());
        if (userRequest.getUserAccount() != null && userAccount == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号不能为空");
        }
        if (userRequest.getUserName() != null && userName == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户名不能为空");
        }
        if (hasDuplicateUser(userAccount, userName, id)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "账号或用户名已存在");
        }

        boolean changed = false;
        boolean authenticationChanged = false;
        if (!Objects.equals(user.getUserAccount(), userAccount)) {
            user.setUserAccount(userAccount);
            changed = true;
        }
        if (!Objects.equals(user.getUserName(), userName)) {
            user.setUserName(userName);
            changed = true;
        }
        if (userRequest.getUserAvatar() != null
                && !Objects.equals(user.getUserAvatar(), userRequest.getUserAvatar())) {
            user.setUserAvatar(userRequest.getUserAvatar());
            changed = true;
        }
        if (userRequest.getUserProfile() != null
                && !Objects.equals(user.getUserProfile(), userRequest.getUserProfile())) {
            user.setUserProfile(userRequest.getUserProfile());
            changed = true;
        }
        if (userRequest.getUserRole() != null) {
            String userRole = requireUserRole(userRequest.getUserRole());
            if (!Objects.equals(user.getUserRole(), userRole)) {
                user.setUserRole(userRole);
                changed = true;
                authenticationChanged = true;
            }
        }
        if (userRequest.getUserPassword() != null) {
            String userPassword = userRequest.getUserPassword();
            if (!StringUtils.hasText(userPassword)) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码不能为空");
            }
            if (!passwordUtils.isEncodingSupported(userPassword)) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "密码编码后不能超过72字节");
            }
            if (!passwordUtils.matches(userPassword, user.getUserPassword())) {
                user.setUserPassword(passwordUtils.encode(userPassword));
                changed = true;
                authenticationChanged = true;
            }
        }
        if (!changed) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "没有需要更新的用户信息");
        }

        int updatedRow = userMapper.updateById(user);
        ThrowUtils.throwIf(updatedRow != 1, ErrorCode.OPERATION_ERROR, "更新用户失败");
        if (authenticationChanged) {
            authVersionService.incrementVersion(id);
        }
        return UserVO.toVO(userMapper.selectById(id));
    }

    @Override
    public UserVO getUserInfo(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_USER);
        }
        return UserVO.toVO(user);
    }

    @Override
    public PageResultVO<UserVO> pageListUser(UserPageRequest userPageRequest) {
        long current = userPageRequest.getCurrent();
        long pageSize = userPageRequest.getPageSize();
        String userRole = trimToNull(userPageRequest.getUserRole());
        if (userRole != null && UserRole.roleToCode(userRole) == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户角色不正确");
        }
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<User>()
                .eq(userPageRequest.getId() != null, User::getId, userPageRequest.getId())
                .like(StringUtils.hasText(userPageRequest.getUserName()),
                        User::getUserName, trimToNull(userPageRequest.getUserName()))
                .like(StringUtils.hasText(userPageRequest.getUserAccount()),
                        User::getUserAccount, trimToNull(userPageRequest.getUserAccount()))
                .like(StringUtils.hasText(userPageRequest.getUserProfile()),
                        User::getUserProfile, trimToNull(userPageRequest.getUserProfile()))
                .eq(userRole != null, User::getUserRole, userRole);

        applyUserSort(queryWrapper, userPageRequest.getSortField(), userPageRequest.getSortOrder());
        Page<User> userPage = userMapper.selectPage(new Page<>(current, pageSize), queryWrapper);
        List<UserVO> records = userPage.getRecords().stream()
                .map(UserVO::toVO)
                .toList();
        return new PageResultVO<>(
                userPage.getCurrent(),
                userPage.getSize(),
                userPage.getTotal(),
                records
        );
    }

    private boolean hasDuplicateUser(String userAccount, String userName, Long excludedId) {
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(userAccount) && StringUtils.hasText(userName)) {
            queryWrapper.and(wrapper -> wrapper
                    .eq(User::getUserAccount, userAccount)
                    .or()
                    .eq(User::getUserName, userName));
        } else if (StringUtils.hasText(userAccount)) {
            queryWrapper.eq(User::getUserAccount, userAccount);
        } else if (StringUtils.hasText(userName)) {
            queryWrapper.eq(User::getUserName, userName);
        } else {
            return false;
        }
        queryWrapper.ne(excludedId != null, User::getId, excludedId);
        return userMapper.selectCount(queryWrapper) > 0;
    }

    private String requireUserRole(Integer roleCode) {
        String userRole = UserRole.codeToUser(roleCode);
        if (userRole == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "用户角色不正确");
        }
        return userRole;
    }

    private void applyUserSort(
            LambdaQueryWrapper<User> queryWrapper,
            String sortField,
            String sortOrder
    ) {
        if (!StringUtils.hasText(sortField)) {
            queryWrapper.orderByDesc(User::getCreateTime, User::getId);
            return;
        }
        String normalizedOrder = StringUtils.hasText(sortOrder)
                ? sortOrder.trim()
                : CommonConstant.SORT_ORDER_ASC;
        if (!CommonConstant.SORT_ORDER_ASC.equals(normalizedOrder)
                && !CommonConstant.SORT_ORDER_DESC.equals(normalizedOrder)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "排序方向不正确");
        }
        boolean ascending = CommonConstant.SORT_ORDER_ASC.equals(normalizedOrder);
        switch (sortField.trim()) {
            case "id" -> queryWrapper.orderBy(true, ascending, User::getId);
            case "userAccount" -> queryWrapper.orderBy(true, ascending, User::getUserAccount);
            case "userName" -> queryWrapper.orderBy(true, ascending, User::getUserName);
            case "userRole" -> queryWrapper.orderBy(true, ascending, User::getUserRole);
            case "createTime" -> queryWrapper.orderBy(true, ascending, User::getCreateTime);
            case "updateTime" -> queryWrapper.orderBy(true, ascending, User::getUpdateTime);
            default -> throw new BusinessException(ErrorCode.PARAMS_ERROR, "不支持的排序字段");
        }
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
