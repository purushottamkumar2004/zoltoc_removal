package com.insightzz.alertService.factory;

import com.insightzz.alertService.enums.ProductType;
import com.insightzz.alertService.processor.AlertProcessor;
import com.insightzz.alertService.processor.Impl.ConveyorAlertProcessor;
import com.insightzz.alertService.processor.Impl.DpcAlertProcessor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AlertProcessorFactory {

    private final ConveyorAlertProcessor conveyorProcessor;
    private final DpcAlertProcessor dpcProcessor;

    public AlertProcessor getProcessor(ProductType product) {

        return switch (product) {
            case CONVEYOR -> conveyorProcessor;
            case DPC -> dpcProcessor;
        };
    }
}
