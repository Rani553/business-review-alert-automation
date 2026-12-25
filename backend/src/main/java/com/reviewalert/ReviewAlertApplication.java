package com.reviewalert;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.reviewalert.scheduler.RunMode;

@SpringBootApplication
public class ReviewAlertApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(ReviewAlertApplication.class);
		if (RunMode.isRunOnce(args)) {
			// One cycle and exit: no web server, so port 8080 is not needed.
			application.setWebApplicationType(WebApplicationType.NONE);
		}
		application.run(args);
	}

}
