package com.cool;

import com.cool.core.code.CodeGenerator;
import com.cool.core.code.CodeModel;
import com.cool.core.code.CodeTypeEnum;
import com.cool.modules.tiktok.entity.ChuanChuanHighQualityMaterialEntity;
import com.cool.modules.tiktok.entity.ChuanChuanFirstPublishMaterialEntity;

public class CoolCodeGeneratorTest {

    public static void main(String[] args) {
        CodeGenerator codeGenerator = new CodeGenerator();
        codeGenerator.init();

        // 1. 一键生成：千川优质素材表全套骨架
        CodeModel highQualityModel = new CodeModel();
        highQualityModel.setType(CodeTypeEnum.ADMIN);
        highQualityModel.setName("千川优质素材指标表");
        highQualityModel.setModule("tiktok");
        highQualityModel.setEntity(ChuanChuanHighQualityMaterialEntity.class);

        codeGenerator.controller(highQualityModel);
        codeGenerator.mapper(highQualityModel);
        codeGenerator.service(highQualityModel);

        // 2. 一键生成：千川首发素材表全套骨架
        CodeModel firstPublishModel = new CodeModel();
        firstPublishModel.setType(CodeTypeEnum.ADMIN);
        firstPublishModel.setName("千川首发素材指标表");
        firstPublishModel.setModule("tiktok");
        firstPublishModel.setEntity(ChuanChuanFirstPublishMaterialEntity.class);

        codeGenerator.controller(firstPublishModel);
        codeGenerator.mapper(firstPublishModel);
        codeGenerator.service(firstPublishModel);

        System.out.println("🎉 恭喜！优质素材与首发素材两套骨架代码已全部一键生成成功！");
    }
}