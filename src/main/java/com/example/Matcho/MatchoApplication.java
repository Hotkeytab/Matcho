package com.example.Matcho;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** Point d’entrée du serveur Spring Boot Matcho. */
@SpringBootApplication
@ComponentScan(basePackages = "com.example.Matcho")
public class MatchoApplication {

	/**
	 * Transmet les arguments de lancement à Spring et initialise le contexte du serveur.
	 *
	 * @param args arguments transmis à Spring Boot
	 */
	public static void main(String[] args) {
		SpringApplication.run(MatchoApplication.class, args);
	}

}
