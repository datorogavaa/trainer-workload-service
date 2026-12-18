package com.epam.gym.workload.component;

import com.epam.gym.workload.model.TrainerWorkload;
import com.epam.gym.workload.repository.TrainerRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Autowired;

import javax.crypto.SecretKey;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

public class WorkloadSteps {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private TrainerRepository repository;

    @LocalServerPort
    private int port;

    @Value("${security.jwt.secret_integration}")
    private String jwtSecret;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Map<String, TrainerWorkload> workloads = new HashMap<>();
    private String trainer;
    private String transactionId;
    private String authorization;
    private ResponseEntity<String> response;

    @Before
    public void resetScenario() {
        trainer = "component-" + UUID.randomUUID();
        transactionId = UUID.randomUUID().toString();
        authorization = "Bearer " + createToken();
        response = null;
        workloads.clear();
        reset(repository);
        when(repository.findByTrainerUsername(anyString()))
                .thenAnswer(invocation -> workloads.get(invocation.getArgument(0)));
        when(repository.save(any(TrainerWorkload.class))).thenAnswer(invocation -> {
            TrainerWorkload workload = invocation.getArgument(0);
            workloads.put(workload.getTrainerUsername(), workload);
            return workload;
        });
    }

    @Given("a workload update {string} on {string} for {int} minutes")
    public void addWorkloadUpdate(String action, String date, int duration) {
        sendWorkloadUpdate(action, date, duration);
        assertEquals(200, response.getStatusCode().value());
    }

    @Given("authentication is {string}")
    public void authenticationIs(String mode) {
        authorization = switch (mode) {
            case "missing" -> null;
            case "invalid" -> "Bearer invalid-token";
            default -> throw new IllegalArgumentException("Unsupported authentication mode: " + mode);
        };
    }

    @When("I send a workload update {string} on {string} for {int} minutes")
    public void sendWorkloadUpdate(String action, String date, int duration) {
        String body = """
                {
                  "trainerUsername": "%s",
                  "trainerFirstName": "Jane",
                  "trainerLastName": "Doe",
                  "isActive": true,
                  "trainingDate": "%s",
                  "trainingDuration": %d,
                  "actionType": "%s"
                }
                """.formatted(trainer, date, duration, action);
        response = exchange("/api/trainers/workloads", HttpMethod.POST, body);
    }

    @When("I request {string}")
    public void request(String path) {
        response = exchange(path.replace("{trainer}", trainer), HttpMethod.GET, null);
    }

    @Then("the response status is {int}")
    public void responseStatusIs(int expectedStatus) {
        assertEquals(expectedStatus, response.getStatusCode().value());
    }

    @Then("the workload request is rejected because the client is unauthenticated")
    public void workloadRequestIsRejectedBecauseClientIsUnauthenticated() {
        assertEquals(401, response.getStatusCode().value());
    }

    @Then("the response field {string} is {string}")
    public void responseFieldIs(String pointer, String expected) throws Exception {
        JsonNode value = responseBody().at(pointer.replace("{trainer}", trainer));
        assertFalse(value.isMissingNode(), "Missing JSON field " + pointer);
        assertEquals(expected.replace("{trainer}", trainer), value.asText());
    }

    @Then("the response field {string} contains {string}")
    public void responseFieldContains(String pointer, String expected) throws Exception {
        JsonNode value = responseBody().at(pointer);
        assertFalse(value.isMissingNode(), "Missing JSON field " + pointer);
        assertTrue(value.asText().contains(expected));
    }

    @Then("the response array {string} has {int} entries")
    public void responseArrayHasEntries(String pointer, int expectedSize) throws Exception {
        JsonNode value = responseBody().at(pointer);
        assertTrue(value.isArray(), "Expected an array at " + pointer);
        assertEquals(expectedSize, value.size());
    }

    @Then("the error transaction ID matches the response header")
    public void errorTransactionIdMatchesResponseHeader() {
        assertEquals(transactionId, response.getHeaders().getFirst("X-Transaction-Id"));
    }

    private ResponseEntity<String> exchange(String path, HttpMethod method, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Transaction-Id", transactionId);
        if (authorization != null) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        return restTemplate.exchange(
                "http://localhost:" + port + path,
                method,
                new HttpEntity<>(body, headers),
                String.class);
    }

    private JsonNode responseBody() throws Exception {
        return objectMapper.readTree(response.getBody());
    }

    private String createToken() {
        SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret));
        return Jwts.builder().subject("component-test").signWith(key).compact();
    }
}
