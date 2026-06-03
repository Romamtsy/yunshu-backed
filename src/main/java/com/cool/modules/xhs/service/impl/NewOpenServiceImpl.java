package com.cool.modules.xhs.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.xhs.entity.NewOpenEntity;
import com.cool.modules.xhs.mapper.NewOpenMapper;
import com.cool.modules.xhs.service.NewOpenService;
import org.springframework.stereotype.Service;
import com.mybatisflex.core.query.QueryWrapper;

import java.util.List;

/**
 * 小红书-新开客户名单
 */
@Service
public class NewOpenServiceImpl extends BaseServiceImpl<NewOpenMapper, NewOpenEntity> implements NewOpenService {

        /**
         * Excel 导入（去重：companyName + cycle）
         */
        @Override
        public void importExcel(List<NewOpenEntity> rows) {

            for (NewOpenEntity row : rows) {

                QueryWrapper qw = QueryWrapper.create()
                        .eq(NewOpenEntity::getCompanyName, row.getCompanyName())
                        .eq(NewOpenEntity::getCycle, row.getCycle());

                NewOpenEntity exist = getOne(qw);

                if (exist == null) {
                    save(row);
                } else {
                    row.setId(exist.getId());
                    updateById(row);
                }
            }
        }

}