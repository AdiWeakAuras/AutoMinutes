# STAGE 1: build
# Using an image just with Gradle + JDK 17 only to compile.
FROM gradle:9.5.1-jdk17 AS build

WORKDIR /app

# Copies only config files of Gradle firstly, to use Docker cache for dependencies.:
# if no changes in build.gradle or settings.gradle, Docker will use the cache and won't re-download dependencies.
COPY build.gradle settings.gradle ./
COPY gradle ./gradle

# now copy the source code, so if there are changes in the source code, Docker will re-run the build.
COPY src ./src

# Building executable jar, skip tests (runs already separately in CI).
RUN gradle bootJar -x test --no-daemon

# STAGE 2: run
# Imagine mult mai mică, doar cu JRE (nu tot JDK-ul), pentru rulare.
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# takes only the jar file from the build stage, and copies it to the current working directory.
# no gradle, no source code, no build files, just the jar file.
COPY --from=build /app/build/libs/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]