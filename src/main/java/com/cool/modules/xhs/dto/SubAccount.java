package com.cool.modules.xhs.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class SubAccount {

    @JsonProperty("virtual_seller_id")
    private String virtualSellerId;

    @JsonProperty("virtual_seller_name")
    private String virtualSellerName;

    @JsonProperty("virtual_seller_status")
    private String virtualSellerStatus;

    @JsonProperty("brand_user_id")
    private String brandUserId;

    @JsonProperty("brand_user_name")
    private String brandUserName;

    @JsonProperty("brand_type")
    private String brandType;

    @JsonProperty("brand_status")
    private String brandStatus;

    @JsonProperty("company_name")
    private String companyName;

    @JsonProperty("advertiser_id")
    private Long advertiserId;

    @JsonProperty("create_time_ms")
    private Long createTimeMs;

    // getter/setter
    public String getVirtualSellerId() {
        return virtualSellerId;
    }

    public void setVirtualSellerId(String virtualSellerId) {
        this.virtualSellerId = virtualSellerId;
    }

    public String getVirtualSellerName() {
        return virtualSellerName;
    }

    public void setVirtualSellerName(String virtualSellerName) {
        this.virtualSellerName = virtualSellerName;
    }

    public String getVirtualSellerStatus() {
        return virtualSellerStatus;
    }

    public void setVirtualSellerStatus(String virtualSellerStatus) {
        this.virtualSellerStatus = virtualSellerStatus;
    }

    public String getBrandUserId() {
        return brandUserId;
    }

    public void setBrandUserId(String brandUserId) {
        this.brandUserId = brandUserId;
    }

    public String getBrandUserName() {
        return brandUserName;
    }

    public void setBrandUserName(String brandUserName) {
        this.brandUserName = brandUserName;
    }

    public String getBrandType() {
        return brandType;
    }

    public void setBrandType(String brandType) {
        this.brandType = brandType;
    }

    public String getBrandStatus() {
        return brandStatus;
    }

    public void setBrandStatus(String brandStatus) {
        this.brandStatus = brandStatus;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public Long getAdvertiserId() {
        return advertiserId;
    }

    public void setAdvertiserId(Long advertiserId) {
        this.advertiserId = advertiserId;
    }

    public Long getCreateTimeMs() {
        return createTimeMs;
    }

    public void setCreateTimeMs(Long createTimeMs) {
        this.createTimeMs = createTimeMs;
    }
}
