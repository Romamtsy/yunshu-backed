package com.cool.modules.xhs.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public class SubAccountData {

    private Integer total;

    @JsonProperty("sub_accounts")
    private List<SubAccount> subAccounts;

    public Integer getTotal() {
        return total;
    }

    public void setTotal(Integer total) {
        this.total = total;
    }

    public List<SubAccount> getSubAccounts() {
        return subAccounts;
    }

    public void setSubAccounts(List<SubAccount> subAccounts) {
        this.subAccounts = subAccounts;
    }
}
