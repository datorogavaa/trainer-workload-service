package com.epam.gym.workload.component;

import com.epam.gym.workload.TrainerWorkloadApplication;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

@CucumberContextConfiguration
@SpringBootTest(
        classes = TrainerWorkloadApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false",
                "security.jwt.secret=Y29tcG9uZW50LXRlc3Qtc2VjcmV0LWtleS1hdC1sZWFzdC0zMi1ieXRlcw=="
        })
public class CucumberSpringConfiguration {
}
