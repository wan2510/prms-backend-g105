plugins {
    java
    id("org.springframework.boot") version "4.0.6"
    id("io.spring.dependency-management") version "1.1.7"
    jacoco
}

group = "com.g105"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

configurations {
    compileOnly {
        extendsFrom(configurations.annotationProcessor.get())
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Web
    implementation("org.springframework.boot:spring-boot-starter-web")

    // JPA + MSSQL
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("com.microsoft.sqlserver:mssql-jdbc")

    // Flyway + MSSQL support
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-sqlserver")

    // Security
    implementation("org.springframework.boot:spring-boot-starter-security")

    // Validation
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // Lombok
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    // Excel import/export (UC-13 Export new-staff accounts, UC-14 Import staff)
    implementation("org.apache.poi:poi-ooxml:5.2.5")

    // JWT
    implementation("io.jsonwebtoken:jjwt-api:0.11.5")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.11.5")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.11.5")

    // DevTools
    developmentOnly("org.springframework.boot:spring-boot-devtools")

    // Test
    // spring-boot-starter-test đã kéo sẵn JUnit 5, Mockito, AssertJ, Hamcrest, JSONPath...
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // Spring Boot 4.0 tách @WebMvcTest và MockMvc auto-config ra module riêng;
    // dù project dùng starter "classic" spring-boot-starter-web, module test cho
    // MVC vẫn cần khai báo riêng (không tự kéo theo spring-boot-starter-test).
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")

    // Spring Boot 4.0 tách @DataJpaTest/TestEntityManager/@AutoConfigureTestDatabase
    // ra module riêng, tương tự @WebMvcTest ở trên — cần khai báo riêng, không tự
    // kéo theo dù project đã có spring-boot-starter-data-jpa.
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")

    // Spring Boot 4.0 tách TestRestTemplate ra module riêng (trước đây có sẵn
    // trong spring-boot-starter-test) -- cần khai báo riêng để dùng trong
    // Integration test (*IT.java) gọi API HTTP thật.
    testImplementation("org.springframework.boot:spring-boot-resttestclient")

    // Test tự dựng ObjectMapper riêng (không @Autowired từ context, xem lý do ở
    // ConflictControllerTest) nên cần khai báo module xử lý LocalDate/OffsetDateTime
    // tường minh — không có nó Jackson ném InvalidDefinitionException khi
    // serialize các DTO có field java.time.* (CreateAllocationRequestReq...).
    // Không ghi version: io.spring.dependency-management đã quản lý khớp đúng
    // version Jackson mà Spring Boot đang dùng.
    testImplementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310")

    // Integration test với SQL Server thật, chạy trong Docker container.
    // spring-boot-testcontainers cho phép dùng @ServiceConnection thay vì tự viết
    // @DynamicPropertySource thủ công (Spring Boot tự nhận diện container MSSQL).
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation(platform("org.testcontainers:testcontainers-bom:1.20.4"))
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:mssqlserver")
}

jacoco {
    toolVersion = "0.8.12"
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
    // *IT.java (integration test) và toàn bộ repository test (@DataJpaTest,
    // cần Docker + MSSQL thật) KHÔNG chạy chung với unit/slice test mặc định
    // -- máy dev cấu hình hạn chế (RAM thấp) dễ bị treo/mất kết nối khi chạy
    // chung. Chạy riêng qua task `repositoryTest` khi cần kiểm tra kỹ, hoặc
    // trên CI server đủ tài nguyên.
    filter {
        excludeTestsMatching("*IT")
        excludeTestsMatching("com.g105.prms_backend.repository.*")
    }
    // Giảm heap JVM test để nhường RAM cho Docker/SQL Server khi chạy full
    // suite trên máy cấu hình hạn chế (repository test cần container thật).
    maxHeapSize = "768m"
    // Chạy tuần tự (không song song hoá theo class) để giảm đỉnh RAM cùng lúc.
    maxParallelForks = 1
    // In ra TỪNG test case (tên + PASSED/FAILED/SKIPPED) trực tiếp lên
    // console khi chạy, không chỉ mỗi dòng tổng BUILD SUCCESSFUL/FAILED.
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Repository test (@DataJpaTest, dùng Testcontainers + schema thật) tách
// riêng khỏi `test` mặc định -- chạy bằng: .\gradlew.bat repositoryTest
// Yêu cầu: Docker daemon đang chạy. KHÔNG tự động chạy kèm `test`/`build`
// thường ngày để tránh treo máy cấu hình hạn chế.
val repositoryTest = tasks.register<Test>("repositoryTest") {
    useJUnitPlatform()
    filter {
        includeTestsMatching("com.g105.prms_backend.repository.*")
    }
    maxHeapSize = "768m"
    maxParallelForks = 1
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

val integrationTest = tasks.register<Test>("integrationTest") {
    useJUnitPlatform()
    filter {
        includeTestsMatching("*IT")
    }
    maxHeapSize = "768m"
    maxParallelForks = 1
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    shouldRunAfter(tasks.test)
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.jacocoTestCoverageVerification {
    violationRules {
        // Ngưỡng 90% branch chỉ áp cho package service — nơi tập trung logic
        // nghiệp vụ nhiều nhánh điều kiện. DTO/entity/config/controller không bị
        // ép cùng ngưỡng vì phần lớn là code khai báo, ép coverage cao ở đó tốn
        // effort không tương xứng lợi ích (xem đánh giá kế hoạch trước đó).
        rule {
            element = "PACKAGE"
            includes = listOf("com.g105.prms_backend.service.*", "com.g105.prms_backend.service")
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.90".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}