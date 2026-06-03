package com.cool.modules.policy.vo;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class BatchPolicyDiffPreviewVO {

    private String title;

    private String applyReason;

    private Integer total;

    private List<Item> items;

    @Getter
    @Setter
    public static class Item {

        private Integer index;

        private String operationType;

        private String operationLabel;

        private String name;

        private String bizId;

        private String accountType;

        private Long policyId;

        private List<DiffField> fields;
    }

    @Getter
    @Setter
    public static class DiffField {

        private String label;

        private Object beforeValue;

        private Object afterValue;

        private String beforeText;

        private String afterText;

        private String changeType;
    }
}
