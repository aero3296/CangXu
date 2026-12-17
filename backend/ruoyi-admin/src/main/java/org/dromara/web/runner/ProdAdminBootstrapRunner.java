package org.dromara.web.runner;

import cn.dev33.satoken.secure.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.dromara.common.core.constant.SystemConstants;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.system.domain.SysUser;
import org.dromara.system.domain.SysUserRole;
import org.dromara.system.mapper.SysUserMapper;
import org.dromara.system.mapper.SysUserRoleMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 生产空库首次启动初始超级管理员引导器：
 * 仅在 prod 环境且尚未存在超级管理员绑定时，读取环境变量创建唯一初始管理员，绝不内置固定口令。
 */
@Slf4j
@Component
@Profile("prod")
@RequiredArgsConstructor
public class ProdAdminBootstrapRunner implements ApplicationRunner {

    private static final Long SUPER_ADMIN_ROLE_ID = 1761300000000000001L;
    private static final Long DEFAULT_DEPT_ID = 1761000000000000103L;

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;

    @Value("${CANGXU_INIT_ADMIN_USERNAME:admin}")
    private String initUsername;

    @Value("${CANGXU_INIT_ADMIN_PASSWORD:}")
    private String initPassword;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) {
        long adminBindings = userRoleMapper.selectCount(
            new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, SUPER_ADMIN_ROLE_ID)
        );
        if (adminBindings > 0) {
            log.info("生产环境已存在超级管理员绑定（{}），跳过初始管理员创建", adminBindings);
            return;
        }
        String username = StringUtils.isNotBlank(initUsername) ? initUsername.trim() : "admin";
        if (StringUtils.isBlank(initPassword) || initPassword.length() < 12) {
            throw new IllegalStateException("生产空库首次启动必须提供不少于 12 位的环境变量 CANGXU_INIT_ADMIN_PASSWORD");
        }
        SysUser existing = userMapper.selectOne(
            new LambdaQueryWrapper<SysUser>().eq(SysUser::getUserName, username)
        );
        Long userId;
        if (existing == null) {
            SysUser admin = new SysUser();
            admin.setUserId(1761100000000000001L);
            admin.setDeptId(DEFAULT_DEPT_ID);
            admin.setUserName(username);
            admin.setNickName("系统管理员");
            admin.setUserType("sys_user");
            admin.setGender("2");
            admin.setStatus(SystemConstants.NORMAL);
            admin.setDelFlag(SystemConstants.NORMAL);
            admin.setPassword(BCrypt.hashpw(initPassword));
            admin.setRemark("生产初始化管理员");
            userMapper.insert(admin);
            userId = admin.getUserId();
        } else {
            userId = existing.getUserId();
        }
        SysUserRole ur = new SysUserRole();
        ur.setUserId(userId);
        ur.setRoleId(SUPER_ADMIN_ROLE_ID);
        userRoleMapper.insert(ur);
        log.info("生产空库初始超级管理员 [{}] 创建完成", username);
    }
}
