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

/** Calls the FastAPI model service ({@code POST /predict}) described by the prediction contract. */
@Slf4j
@Component
@ConditionalOnProperty(name = "ml.mode", havingValue = "remote")
public class RemotePredictionClient implements PredictionClient {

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
        try {
            return restClient.post()
                    .uri(predictPath)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(PredictionResponse.class);
        } catch (HttpClientErrorException ex) {
            // 422: our request broke the contract. Inputs are validated before, so this is an integration bug.
            log.error("Model service rejected the request: {}", ex.getResponseBodyAsString());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "prediction_rejected", "The model service rejected the request");
        } catch (RestClientException ex) {
            // 503 no_deployed_model, timeout, or service down
            throw new PredictionUnavailableException("Model service call failed: " + ex.getMessage(), ex);
        }
    }
}
