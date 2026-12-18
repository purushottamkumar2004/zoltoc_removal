package com.insightzz.alertService.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Person who pressed the button")
public class ActionSenderDTO {
    @JsonProperty("name")
    @Schema(description = "WhatsApp profile name", example = "Ravi Kumar")
    private String name;
    @JsonProperty("empId")
    @Schema(description = "Phone number of the presser, digits with country code (historic field name)", example = "919800000001")
    private String empId;
}
