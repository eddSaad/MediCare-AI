package com.medicare.backend.prediction;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Placeholder to develop without the model service: always answers probability 0.0. */
@Component
@ConditionalOnProperty(name = "ml.mode", havingValue = "static", matchIfMissing = true)
public class StaticPredictionClient implements PredictionClient {

    public static final String MODEL_NAME = "static";
    public static final String MODEL_VERSION = "preview";

    @Override
    public PredictionResponse predict(PredictionRequest request) {
        return new PredictionResponse(UUID.randomUUID().toString(), MODEL_NAME, MODEL_VERSION, "low", 0.0);
    }
}
