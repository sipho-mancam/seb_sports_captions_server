package com.seb4vision.SportsCaptionsServer;

import com.ignite.mse.config.MseClientProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication(scanBasePackages = {"com.seb4vision.SportsCaptionsServer", "com.ignite.mse"})
@EnableConfigurationProperties(MseClientProperties.class)
public class SportsCaptionsServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(SportsCaptionsServerApplication.class, args);
	}

}
