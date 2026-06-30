package nl.g4d.throphies;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ImportRuntimeHints;

@SpringBootApplication
@ImportRuntimeHints(NativeHints.class)
public class ThrophiesApplication {

    public static void main(String[] args) {
        SpringApplication.run(ThrophiesApplication.class, args);
    }
}
