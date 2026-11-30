package com.smartshipment.e2e;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.UUID;
import java.sql.DriverManager;

import com.smartshipment.SmartShipmentTrackingApplication;
import org.springframework.boot.SpringApplication;

/** Starts the backend used by browser tests and UAT sessions. */
public class E2eApplication {
    public static void main(String[] args) throws Exception {
        String schema = "e2e_" + UUID.randomUUID().toString().replace("-", "");
        boolean postgres = "postgres".equals(System.getenv("E2E_DATABASE"));
        if (postgres) {
            Properties local = new Properties();
            if (Files.exists(Path.of(".env"))) {
                try (var reader = Files.newBufferedReader(Path.of(".env"))) { local.load(reader); }
            }
            System.setProperty("spring.datasource.url", setting("DB_URL", local));
            System.setProperty("spring.datasource.username", setting("DB_USERNAME", local));
            System.setProperty("spring.datasource.password", setting("DB_PASSWORD", local));
        } else {
            System.setProperty("spring.datasource.url", "jdbc:h2:mem:" + schema + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
            System.setProperty("spring.datasource.username", "sa");
            System.setProperty("spring.datasource.password", "");
        }
        if (args.length == 1 && args[0].equals("--list-schemas")) {
            try (var connection = connection(); var schemas = connection.getMetaData().getSchemas()) {
                while (schemas.next()) {
                    String name = schemas.getString("TABLE_SCHEM");
                    if (name.matches("e2e_[a-f0-9]{32}")) System.out.println(name);
                }
            }
            return;
        }
        if (args.length == 1 && args[0].startsWith("--drop-schema=")) {
            dropSchema(args[0].substring("--drop-schema=".length()));
            return;
        }
        if (args.length == 1 && args[0].equals("--backend-tests")) {
            var command = new java.util.ArrayList<String>();
            if (System.getProperty("os.name").toLowerCase().contains("win")) {
                command.addAll(java.util.List.of("cmd.exe", "/d", "/s", "/c", "mvnw.cmd"));
            } else command.add("./mvnw");
            command.addAll(java.util.List.of("-Dlogging.level.root=ERROR",
                    "-Dspring.jpa.properties.hibernate.default_schema=" + schema,
                    "-Dspring.jpa.properties.hibernate.hbm2ddl.create_namespaces=true", "test"));
            ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
            builder.environment().put("SPRING_DATASOURCE_URL", System.getProperty("spring.datasource.url"));
            builder.environment().put("SPRING_DATASOURCE_USERNAME", System.getProperty("spring.datasource.username"));
            builder.environment().put("SPRING_DATASOURCE_PASSWORD", System.getProperty("spring.datasource.password"));
            int result;
            try { result = builder.start().waitFor(); }
            finally { dropSchema(schema); }
            if (result != 0) System.exit(result);
            return;
        }
        System.setProperty("server.port", System.getenv().getOrDefault("E2E_BACKEND_PORT", "18080"));
        System.setProperty("server.address", "127.0.0.1");
        System.setProperty("spring.profiles.active", "e2e");
        System.setProperty("spring.jpa.hibernate.ddl-auto", "create-drop");
        System.setProperty("spring.jpa.properties.hibernate.default_schema", schema);
        System.setProperty("spring.jpa.properties.hibernate.hbm2ddl.create_namespaces", "true");
        System.setProperty("app.public-tracking-base-url", "http://127.0.0.1:"
                + System.getenv().getOrDefault("E2E_FRONTEND_PORT", "13000") + "/tracking");
        System.setProperty("logging.level.root", "ERROR");
        System.out.println("E2E database=" + (postgres ? "PostgreSQL" : "H2") + ", schema=" + schema);
        SpringApplication.run(new Class<?>[] { SmartShipmentTrackingApplication.class, E2eFixtures.class }, args);
    }

    private static java.sql.Connection connection() throws Exception {
        return DriverManager.getConnection(System.getProperty("spring.datasource.url"),
                System.getProperty("spring.datasource.username"), System.getProperty("spring.datasource.password"));
    }

    private static void dropSchema(String schema) throws Exception {
        if (!schema.matches("e2e_[a-f0-9]{32}")) throw new IllegalArgumentException("Not an E2E schema");
        try (var connection = connection(); var statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
        System.out.println("Removed isolated schema: " + schema);
    }

    private static String setting(String key, Properties local) {
        String value = System.getenv().getOrDefault("E2E_" + key,
                System.getenv().getOrDefault(key, local.getProperty(key)));
        if (value == null) throw new IllegalStateException("Missing E2E database setting: " + key);
        return value;
    }
}
