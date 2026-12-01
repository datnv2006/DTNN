package com.fis.jobrunr;

import com.fis.jobrunr.controller.JobController;
import com.fis.jobrunr.controller.MonitorController;
import com.fis.jobrunr.controller.ThreadManagementController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:jobrunr;MODE=Oracle;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "jobrunr.background-job-server.enabled=false",
        "backend.security.require-authentication=false"
})
class JobrunApplicationSmokeTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void startsWithManagementMonitoringAndJobControllers() {
        assertThat(context.getBean(ThreadManagementController.class)).isNotNull();
        assertThat(context.getBean(MonitorController.class)).isNotNull();
        assertThat(context.getBean(JobController.class)).isNotNull();
    }
}
