package com.zxf.ticketdispatcher.config;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration
public class FlywayConfig {

    /**
     * Flyway bean: runs migrations during bean creation, before JPA EntityManagerFactory
     * is initialized. The BeanFactoryPostProcessor below ensures entityManagerFactory
     * depends on this bean, guaranteeing the migration order.
     */
    @Bean
    public Flyway flyway(DataSource dataSource) {
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load();
        flyway.migrate();
        return flyway;
    }

    /**
     * Forces the JPA EntityManagerFactory bean to depend on the Flyway bean,
     * ensuring migrations run before Hibernate schema validation.
     */
    @Bean
    public static BeanFactoryPostProcessor flywayDependencyEnforcer() {
        return beanFactory -> {
            if (beanFactory.containsBeanDefinition("entityManagerFactory")) {
                BeanDefinition bd = beanFactory.getBeanDefinition("entityManagerFactory");
                String[] dependsOn = bd.getDependsOn();
                if (dependsOn == null || java.util.Arrays.stream(dependsOn).noneMatch("flyway"::equals)) {
                    bd.setDependsOn("flyway");
                }
            }
        };
    }
}
