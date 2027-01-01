package com.medicare.backend.prediction;

import com.medicare.backend.config.MlProperties;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.exception.PredictionUnavailableException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.Set;

/** Calls the FastAPI model service ({@code POST /api/v1/predictions/diabetes}) described by the prediction contract. */
@Slf4j
@Component
@ConditionalOnProperty(name = "ml.mode", havingValue = "remote")
public class RemotePredictionClient implements PredictionClient {

    private static final Set<String> RISK_LABELS = Set.of("low", "medium", "high");

    private final RestClient restClient;
    private final String predictPath;

    public RemotePredictionClient(MlProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.timeout());
        requestFactory.setReadTimeout(properties.timeout());

        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                // Buffered so the body is sent with a Content-Length header instead of chunked
                .requestFactory(new BufferingClientHttpRequestFactory(requestFactory))
                .build();
        this.predictPath = properties.predictPath();
    }

    @Override
    public PredictionResponse predict(PredictionRequest request) {
        PredictionResponse response;
        try {
            response = restClient.post()
                    .uri(predictPath)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(PredictionResponse.class);
        } catch (HttpClientErrorException ex) {
            // 422: our request broke the contract. Inputs are validated before, so this is an integration bug.
            // Only the status is logged: the body could repeat the patient's values.
            log.error("Model service rejected the request: HTTP {}", ex.getStatusCode().value());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "prediction_rejected", "The model service rejected the request");
        } catch (RestClientResponseException ex) {
            // 503 no_deployed_model or internal error of the model service
            throw new PredictionUnavailableException("Model service answered HTTP " + ex.getStatusCode().value(), ex);
        } catch (RestClientException ex) {
            // Timeout, service down or unreadable answer. The message is not used: it can quote the response.
            throw new PredictionUnavailableException("Model service call failed: " + ex.getClass().getSimpleName(), ex);
        }
        if (!isComplete(response)) {
            throw new PredictionUnavailableException("Model service gave an incomplete answer");
        }
        return response;
    }

    // Better no result than a false score
    private static boolean isComplete(PredictionResponse response) {
        return response != null
                && response.predictionId() != null
                && response.modelName() != null
                && response.modelVersion() != null
                && response.riskLabel() != null && RISK_LABELS.contains(response.riskLabel())
                && response.probability() != null && response.probability() >= 0 && response.probability() <= 1;
    }
}
