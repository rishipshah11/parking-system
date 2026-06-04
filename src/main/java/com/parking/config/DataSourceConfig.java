package com.parking.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import jakarta.persistence.EntityManagerFactory;
import javax.sql.DataSource;
import java.util.HashMap;
import java.util.Map;

/**
 * SYSTEM DESIGN — CQRS Dual DataSource (MySQL)
 *
 * Write DataSource → MySQL Primary   (INSERT / UPDATE / DELETE)
 * Read  DataSource → MySQL Replica   (SELECT — all availability queries)
 *
 * HikariCP pools are tuned per workload:
 *   WritePool: max 10  — fewer connections, write-heavy transactions
 *   ReadPool:  max 25  — more connections, short read-only queries
 */
@Configuration
@EnableTransactionManagement
public class DataSourceConfig {

    // ─── WRITE DataSource (MySQL Primary) ────────────────────

    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource.write")
    public DataSourceProperties writeDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "writeDataSource")
    @Primary
    public HikariDataSource writeDataSource() {
        return writeDataSourceProperties()
                .initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .build();
    }

    @Bean(name = "writeEntityManagerFactory")
    @Primary
    public LocalContainerEntityManagerFactoryBean writeEntityManagerFactory(
            @Qualifier("writeDataSource") DataSource dataSource) {
        return buildEntityManagerFactory(dataSource, "write");
    }

    @Bean(name = "writeTransactionManager")
    @Primary
    public PlatformTransactionManager writeTransactionManager(
            @Qualifier("writeEntityManagerFactory") EntityManagerFactory emf) {
        return new JpaTransactionManager(emf);
    }

    // ─── READ DataSource (MySQL Replica) ─────────────────────

    @Bean
    @ConfigurationProperties("spring.datasource.read")
    public DataSourceProperties readDataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "readDataSource")
    public HikariDataSource readDataSource() {
        return readDataSourceProperties()
                .initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .build();
    }

    @Bean(name = "readEntityManagerFactory")
    public LocalContainerEntityManagerFactoryBean readEntityManagerFactory(
            @Qualifier("readDataSource") DataSource dataSource) {
        return buildEntityManagerFactory(dataSource, "read");
    }

    @Bean(name = "readTransactionManager")
    public PlatformTransactionManager readTransactionManager(
            @Qualifier("readEntityManagerFactory") EntityManagerFactory emf) {
        return new JpaTransactionManager(emf);
    }

    // ─── Shared Helper ────────────────────────────────────────

    private LocalContainerEntityManagerFactoryBean buildEntityManagerFactory(
            DataSource dataSource, String unitName) {

        LocalContainerEntityManagerFactoryBean em =
                new LocalContainerEntityManagerFactoryBean();
        em.setDataSource(dataSource);
        em.setPackagesToScan("com.parking.domain");
        em.setPersistenceUnitName(unitName);
        em.setJpaVendorAdapter(new HibernateJpaVendorAdapter());

        Map<String, Object> props = new HashMap<>();
        props.put("hibernate.hbm2ddl.auto",                           "validate");
        props.put("hibernate.dialect",                                 "org.hibernate.dialect.MySQLDialect");
        props.put("hibernate.show_sql",                                false);
        props.put("hibernate.connection.CharSet",                      "utf8mb4");
        props.put("hibernate.connection.characterEncoding",            "utf8mb4");
        props.put("hibernate.connection.useUnicode",                   true);
        em.setJpaPropertyMap(props);

        return em;
    }
}

// Write repositories → MySQL Primary
@Configuration
@EnableJpaRepositories(
    basePackages            = "com.parking.repository.write",
    entityManagerFactoryRef = "writeEntityManagerFactory",
    transactionManagerRef   = "writeTransactionManager"
)
class WriteRepositoryConfig {}

// Read repositories → MySQL Replica
@Configuration
@EnableJpaRepositories(
    basePackages            = "com.parking.repository.read",
    entityManagerFactoryRef = "readEntityManagerFactory",
    transactionManagerRef   = "readTransactionManager"
)
class ReadRepositoryConfig {}
