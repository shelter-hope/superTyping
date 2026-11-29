package com.typinggame.user.service;

import com.typinggame.user.entity.UserInfo;

/**
 * 领域服务接口。
 */
public interface UserRegistrationInitService {
    void initForNewUser(UserInfo user);
}