package com.epam.gym.workload.component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class WorkloadSteps {

    private static final String TEST_SECRET =
            "Y29tcG9uZW50LXRlc3Qtc2VjcmV0LWtleS1hdC1sZWFzdC0zMi1ieXRlcw==";

    @Autowired
    private TestRestTemplate client;

    @Autowired
    private ObjectMapper objectMapper;

    private String trainer;
    private String authorization;
    private ResponseEntity<String> response;

    @Before
    public void setUp() {
        trainer = "trainer-" + UUID.randomUUID();
        authorization = "Bearer " + Jwts.builder()
                .subject("component-test")
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(TEST_SECRET)))
                .compact();
    }

    @Given("a workload update {string} on {string} for {int} minutes")
    public void existingUpdate(String action, String date, int duration) {
        sendUpdate(action, date, duration);
        assertEquals(200, response.getStatusCode().value());
    }

    @Given("authentication is {string}")
    public void authenticationIs(String mode) {
        switch (mode) {
            case "missing" -> authorization = null;
            case "invalid" -> authorization = "Bearer invalid-token";
            default -> throw new IllegalArgumentException("Unknown authentication mode: " + mode);
        }
    }

    @When("I send a workload update {string} on {string} for {int} minutes")
    public void sendUpdate(String action, String date, int duration) {
        Map<String, Object> body = Map.of(
                "trainerUsername", trainer,
                "trainerFirstName", "Jane",
                "trainerLastName", "Doe",
                "isActive", true,
                "trainingDate", date,
                "trainingDuration", duration,
                "actionType", action);
        HttpHeaders headers = headers();
        headers.setContentType(MediaType.APPLICATION_JSON);
        response = client.exchange("/api/trainers/workloads", HttpMethod.POST,
                new HttpEntity<>(body, headers), String.class);
    }

    @When("I request {string}")
    public void request(String path) {
        response = client.exchange(path.replace("{trainer}", trainer), HttpMethod.GET,
                new HttpEntity<>(headers()), String.class);
    }

    @Then("the response status is {int}")
    public void responseStatus(int status) {
        assertEquals(status, response.getStatusCode().value());
    }

    @Then("the response field {string} is {string}")
    public void responseFieldIs(String pointer, String expected) throws Exception {
        JsonNode node = objectMapper.readTree(response.getBody()).at(pointer);
        assertFalse(node.isMissingNode(), "Missing JSON field " + pointer);
        assertEquals(expected.replace("{trainer}", trainer), node.asText());
    }

    @Then("the response field {string} contains {string}")
    public void responseFieldContains(String pointer, String expected) throws Exception {
        JsonNode node = objectMapper.readTree(response.getBody()).at(pointer);
        assertFalse(node.isMissingNode(), "Missing JSON field " + pointer);
        assertTrue(node.asText().contains(expected), node.asText());
    }

    @Then("the response array {string} has {int} entries")
    public void responseArraySize(String pointer, int size) throws Exception {
        JsonNode node = objectMapper.readTree(response.getBody()).at(pointer);
        assertTrue(node.isArray(), "Expected an array at " + pointer);
        assertEquals(size, node.size());
    }

    @Then("the error transaction ID matches the response header")
    public void errorTransactionIdMatchesHeader() throws Exception {
        String header = response.getHeaders().getFirst("X-Transaction-Id");
        assertNotNull(header);
        assertEquals(header, objectMapper.readTree(response.getBody()).path("transactionId").asText());
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        if (authorization != null) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }
        return headers;
    }
}
