package app.frameline;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class FramelineApplication {
    public static void main(String[] args) {
        SpringApplication.run(FramelineApplication.class, args);
    }
}
