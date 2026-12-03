package io.github.varshasellen.vod;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VodPublishingPipelineApplication {

    public static void main(String[] args) {
        SpringApplication.run(VodPublishingPipelineApplication.class, args);
    }
}
