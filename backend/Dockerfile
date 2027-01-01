# ---- Build: compile the jar with the Maven wrapper ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Dependencies first, so they stay cached while only the code changes
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q dependency:go-offline

COPY src src
RUN ./mvnw -q -DskipTests package

# ---- Run: JRE only ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/backend-*.jar app.jar
RUN useradd --uid 10001 --no-create-home --shell /usr/sbin/nologin medicare
USER medicare
EXPOSE 8080
# Fixed memory, for a container limit of 768 MB. Exit when it is full, so that Docker restarts the service.
ENTRYPOINT ["java", "-Xmx384m", "-XX:MaxMetaspaceSize=192m", "-XX:ReservedCodeCacheSize=64m", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
