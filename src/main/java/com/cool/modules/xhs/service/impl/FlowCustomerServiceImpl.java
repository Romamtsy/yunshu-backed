package com.cool.modules.xhs.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.xhs.entity.FlowCustomerEntity;
import com.cool.modules.xhs.mapper.FlowCustomerMapper;
import com.cool.modules.xhs.service.FlowCustomerService;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 小红书-双月流转客户名单
 */
@Service
public class FlowCustomerServiceImpl
        extends BaseServiceImpl<FlowCustomerMapper, FlowCustomerEntity>
        implements FlowCustomerService {

    /**
     * Excel 导入逻辑（去重：customerGroup + cycle）
     */
    @Override
    public void importExcel(List<FlowCustomerEntity> rows) {

        for (FlowCustomerEntity row : rows) {

            QueryWrapper qw = QueryWrapper.create()
                    .eq(FlowCustomerEntity::getCustomerGroup, row.getCustomerGroup())
                    .eq(FlowCustomerEntity::getCycle, row.getCycle());

            FlowCustomerEntity exist = getOne(qw);

            if (exist == null) {
                // 不存在 → 插入
                save(row);
            } else {
                // 存在 → 更新
                row.setId(exist.getId());
                updateById(row);
            }
        }
    }
}
