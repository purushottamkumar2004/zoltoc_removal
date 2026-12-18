package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.databind.JsonNode;
import com.insightzz.alertService.enums.ProductType;
import lombok.Data;

@Data
@Schema(description = "Alert to create: product, site and the defect (payload shape depends on product)")
public class CreateAlertRequest {
    @Schema(description = "Product that detected the defect", example = "DPC")
    private ProductType product;

    @Schema(description = "Site; decides the WhatsApp provider and recipients (alerts.provider.<product>.<location>)", example = "UTCL-Baga")
    private String projectLocation;

    @Schema(description = "The defect. DPC: DpcAlertRequest; CONVEYOR: ConveyorAlertRequest", oneOf = {DpcAlertRequest.class, ConveyorAlertRequest.class})
    private JsonNode payload;
}
