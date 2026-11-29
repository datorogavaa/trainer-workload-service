# Trainer workload service

## Component tests

Run `mvn test` to execute the unit tests and the Cucumber component tests, or
`mvn -Dtest=CucumberComponentTest test` to run only the component tests.
The scenarios start the actual application on a random local port, exercise its
HTTP API and JWT security, and use the service's in-memory repository. Discovery
is disabled for the tests, so no Eureka server is required. Each scenario uses
a unique trainer to keep its data independent.
