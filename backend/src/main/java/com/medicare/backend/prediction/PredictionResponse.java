package com.medicare.backend.prediction;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Successful answer of the model service (contract section 3.1). */
public record PredictionResponse(
        @JsonProperty("prediction_id") String predictionId,
        @JsonProperty("model_name") String modelName,
        @JsonProperty("model_version") String modelVersion,
        @JsonProperty("risk_label") String riskLabel,
        @JsonProperty("probability") Double probability
) {
}
