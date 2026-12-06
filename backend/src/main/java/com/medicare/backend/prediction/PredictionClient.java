package com.medicare.backend.prediction;

/** Gives a diabetes risk prediction for one set of raw inputs. */
public interface PredictionClient {

    PredictionResponse predict(PredictionRequest request);
}
