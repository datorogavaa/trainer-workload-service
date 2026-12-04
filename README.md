# Trainer workload service

## Component tests

Run `mvn test` to execute the unit tests and the Cucumber component tests, or
`mvn -Dtest=CucumberComponentTest test` to run only the component tests.
The scenarios start the actual application on a random local port, exercise its
HTTP API and JWT security, and use an in-memory test double for the Mongo
repository. Mongo index creation, JMS listener startup, and service discovery
are disabled, so no external services are required. Each scenario uses an
isolated trainer store.
