package com.iskoeats;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class IskoeatsBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(IskoeatsBackendApplication.class, args);
	}

}
