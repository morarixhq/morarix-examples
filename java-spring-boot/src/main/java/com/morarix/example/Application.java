package com.morarix.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        // .env.morarix may already be loaded into the shell environment by
        // the engineer's own tooling; if not, load it directly. Harmless
        // either way. This must happen before SpringApplication.run()
        // builds the context, since AppConfig's @Bean methods read these
        // values as system properties while the context is assembled.
        MorarixEnv.load(".env.morarix");

        SpringApplication.run(Application.class, args);
    }
}
