package com.g105.prms_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;


@SpringBootApplication
@EnableScheduling
public class PrmsBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(PrmsBackendApplication.class, args);
	}
	
}
