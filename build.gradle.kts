plugins {
    java
    id("org.springframework.boot") version "4.1.4"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.claimbridge"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

val cxfVersion = "4.2.3"
val cxfCodegen = configurations.create("cxfCodegen")
val generatedSoapSources = layout.buildDirectory.dir("generated/sources/cxf")

val wsdl2java = tasks.register<JavaExec>("wsdl2java") {
    description = "Generates the PolicyCore SOAP client from its WSDL."
    val wsdl = layout.projectDirectory.file("src/main/resources/wsdl/policycore.wsdl")
    inputs.file(wsdl)
    outputs.dir(generatedSoapSources)
    classpath = cxfCodegen
    mainClass = "org.apache.cxf.tools.wsdlto.WSDLToJava"
    args("-d", generatedSoapSources.get().asFile.path,
        "-p", "com.claimbridge.policycore.soap",
        "-wsdlLocation", "classpath:wsdl/policycore.wsdl",
        "-suppress-generated-date",
        wsdl.asFile.path)
}

sourceSets.main {
    java.srcDir(wsdl2java)
}

dependencyManagement {
    imports {
        mavenBom("org.apache.camel.springboot:camel-spring-boot-bom:4.22.3")
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.apache.camel.springboot:camel-spring-boot-starter")
    implementation("org.apache.camel.springboot:camel-platform-http-starter")
    implementation("org.apache.camel.springboot:camel-jackson-starter")
    implementation("org.apache.camel.springboot:camel-openapi-java-starter")
    implementation("org.apache.camel.springboot:camel-file-starter")
    implementation("org.apache.camel.springboot:camel-csv-starter")
    implementation("org.apache.camel.springboot:camel-cxf-soap-starter")
    implementation("org.apache.camel.springboot:camel-resilience4j-starter")
    implementation("org.apache.camel.springboot:camel-kafka-starter")
    implementation("org.apache.camel.springboot:camel-micrometer-starter")
    implementation("org.apache.camel.springboot:camel-mdc-starter")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    cxfCodegen("org.apache.cxf:cxf-tools-wsdlto-frontend-jaxws:$cxfVersion")
    cxfCodegen("org.apache.cxf:cxf-tools-wsdlto-databinding-jaxb:$cxfVersion")

    testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.apache.camel:camel-test-spring-junit6")
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-kafka")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    useJUnitPlatform()
    systemProperty("cxf.codegen.version", cxfVersion)
}
