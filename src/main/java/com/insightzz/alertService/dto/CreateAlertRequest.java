package com.insightzz.alertService.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.insightzz.alertService.enums.ProductType;
import lombok.Data;

@Data
public class CreateAlertRequest {
    private ProductType product;

    private String projectLocation;

    private JsonNode payload;
}
