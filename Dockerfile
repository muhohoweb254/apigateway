FROM gradle:7.5-jdk17 AS build
LABEL authors="jeremy"
WORKDIR /app

# Use gradle wrapper if available, otherwise use system gradle
COPY gradlew /app/
COPY gradle /app/gradle
RUN chmod +x gradlew

# Copy gradle files for dependency caching
COPY build.gradle.kts settings.gradle.kts /app/
RUN ./gradlew dependencies --no-daemon --stacktrace || return 0

# Copy everything and build with memory constraints
COPY . /app
RUN ./gradlew clean build --no-daemon -x test --stacktrace \
    -Dorg.gradle.jvmargs="-Xmx1024m -XX:MaxMetaspaceSize=512m" \
    --max-workers=2

FROM openjdk:17-jdk-slim
WORKDIR /app
COPY --from=build /app/build/libs/apigateway-v1-0.0.1-SNAPSHOT.jar /app/apigateway.jar
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=prod
CMD ["java", "-jar", "apigateway.jar"]