package com.epam.gym.workload.component;

import com.epam.gym.workload.repository.TrainerRepository;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

@CucumberContextConfiguration
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "spring.jms.listener.auto-startup=false",
                "management.health.mongo.enabled=false",
                "spring.data.mongodb.auto-index-creation=false",
                "spring.autoconfigure.exclude=de.flapdoodle.embed.mongo.spring.autoconfigure.EmbeddedMongoAutoConfiguration"
        })
public class CucumberSpringConfiguration {

    @MockBean
    TrainerRepository repository;
}
