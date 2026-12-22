# SPDX-License-Identifier: BSD-3-Clause
# Package C console runner: the c-vivo-spike client behind a small HTTP endpoint, so the
# POC console's "Send a VIVO paper to DSpace" button can run it. Builds and tests with Maven,
# runs on a JRE. No extra dependencies beyond the JDK.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src ./src
# The JUnit tests run here too, so a broken build never starts.
RUN mvn -q -B package

FROM eclipse-temurin:17-jre
COPY --from=build /src/target/c-vivo-spike.jar /app/c-vivo-spike.jar
USER 65534
EXPOSE 8090
CMD ["java", "-cp", "/app/c-vivo-spike.jar", "org.vivoweb.webapp.sword.cli.ConsoleServer"]
