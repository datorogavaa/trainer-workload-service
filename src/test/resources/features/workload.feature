Feature: Trainer workload service
  The service maintains monthly training duration for authenticated clients.

  Scenario: Aggregate and subtract training durations without affecting other months
    Given a workload update "ADD" on "2026-01-03" for 60 minutes
    And a workload update "ADD" on "2026-01-10" for 30 minutes
    And a workload update "ADD" on "2026-02-01" for 45 minutes
    And a workload update "DELETE" on "2026-01-03" for 20 minutes
    When I request "/api/trainers/{trainer}/workloads/2026/1"
    Then the response status is 200
    And the response field "/trainerUsername" is "{trainer}"
    And the response field "/year" is "2026"
    And the response field "/month" is "1"
    And the response field "/trainingSummaryDuration" is "70"
    When I request "/api/trainers/workloads/{trainer}/months?year=2026&month=2"
    Then the response status is 200
    And the response field "/trainingSummaryDuration" is "45"

  Scenario: Deleting more than the recorded duration removes the month
    Given a workload update "ADD" on "2026-01-03" for 60 minutes
    And a workload update "DELETE" on "2026-01-03" for 90 minutes
    When I request "/api/trainers/workloads/{trainer}"
    Then the response status is 200
    And the response field "/trainerUsername" is "{trainer}"
    And the response field "/trainerFirstName" is "Jane"
    And the response field "/trainerLastName" is "Doe"
    And the response field "/trainerStatus" is "true"
    And the response array "/years" has 0 entries
    When I request "/api/trainers/{trainer}/workloads/2026/1"
    Then the response status is 200
    And the response field "/trainingSummaryDuration" is "0"

  Scenario: The alternate full summary endpoint returns the recorded month
    Given a workload update "ADD" on "2025-12-03" for 75 minutes
    When I request "/api/trainers/{trainer}/workloads"
    Then the response status is 200
    And the response field "/years/0/year" is "2025"
    And the response field "/years/0/months/0/month" is "DECEMBER"
    And the response field "/years/0/months/0/trainingSummaryDuration" is "75"

  Scenario: Unknown trainers return a correlated error
    When I request "/api/trainers/{trainer}/workloads"
    Then the response status is 404
    And the response field "/status" is "404"
    And the response field "/message" contains "No workload found for trainer"
    And the error transaction ID matches the response header

  Scenario: Invalid updates are rejected without creating a workload
    When I send a workload update "ADD" on "2026-01-03" for 0 minutes
    Then the response status is 400
    And the response field "/message" contains "trainingDuration"
    And the error transaction ID matches the response header
    When I request "/api/trainers/{trainer}/workloads"
    Then the response status is 404

  Scenario: An unknown action is rejected
    When I send a workload update "REPLACE" on "2026-01-03" for 60 minutes
    Then the response status is 400
    And the response field "/message" is "Malformed request body"

  Scenario Outline: Only authenticated clients can access workloads
    Given authentication is "<authentication>"
    When I send a workload update "ADD" on "2026-01-03" for 60 minutes
    Then the workload request is rejected because the client is unauthenticated
    When I request "/api/trainers/{trainer}/workloads"
    Then the workload request is rejected because the client is unauthenticated

    Examples:
      | authentication |
      | missing        |
      | invalid        |
