package mtg.admin.testadmin.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Test Administration: Test Maintenance and Test Scheduling over the Test Database. */
@SpringBootApplication(scanBasePackages = "mtg.admin.testadmin")
@AutoConfigurationPackage(basePackages = "mtg.admin.testadmin")
public class TestAdminApplication {

    public static void main(String[] args) {
        SpringApplication.run(TestAdminApplication.class, args);
    }
}
