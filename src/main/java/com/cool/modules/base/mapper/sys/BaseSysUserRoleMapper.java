package com.cool.modules.base.mapper.sys;

import com.mybatisflex.core.BaseMapper;
import com.cool.modules.base.entity.sys.BaseSysUserRoleEntity;
import io.lettuce.core.dynamic.annotation.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 系统用户角色
 */
public interface BaseSysUserRoleMapper extends BaseMapper<BaseSysUserRoleEntity> {
    @Select("SELECT COUNT(1) FROM base_sys_user_role WHERE user_id = #{userId} AND role_id = #{roleId}")
    Long selectCountByUserAndRole(@Param("userId") Long userId, @Param("roleId") Long roleId);
}
