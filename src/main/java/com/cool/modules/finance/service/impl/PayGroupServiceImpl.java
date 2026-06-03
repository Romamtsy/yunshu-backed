package com.cool.modules.finance.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.finance.entity.PayGroupEntity;
import com.cool.modules.finance.mapper.PayGroupMapper;
import com.cool.modules.finance.service.PayGroupService;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 财务-集团打款方映射
 */
@Service
public class PayGroupServiceImpl extends BaseServiceImpl<PayGroupMapper, PayGroupEntity> implements PayGroupService {


        @Override
        public List<String> getGroupListByPlatform(String platform) {

            if (platform == null || platform.isBlank()) {
                return List.of();
            }

            // SELECT DISTINCT group_name FROM fin_pay_group WHERE platform = ?
            List<PayGroupEntity> list = this.list(
                    QueryWrapper.create()
                            .select(PayGroupEntity::getGroupName)
                            .eq(PayGroupEntity::getPlatform, platform)
                            .isNotNull(PayGroupEntity::getGroupName)
                            .groupBy(PayGroupEntity::getGroupName)
                            .orderBy(PayGroupEntity::getGroupName, true)
            );

            return list.stream()
                    .map(PayGroupEntity::getGroupName)
                    .filter(name -> name != null && !name.isBlank())
                    .distinct()
                    .toList();
        }
}