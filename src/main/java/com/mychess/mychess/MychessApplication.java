package com.mychess.mychess;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MychessApplication {

	public static void main(String[] args) {
		SpringApplication.run(MychessApplication.class, args);
	}

}
