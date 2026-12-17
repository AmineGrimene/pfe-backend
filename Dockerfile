FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /build
COPY mvnw pom.xml ./
COPY .mvn/wrapper/maven-wrapper.properties .mvn/wrapper/
COPY src/main/ src/main/
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN mkdir -p /data/photos && chown 10001:10001 /data/photos
COPY --from=build /build/target/demopfe-*.jar /app/backend.jar
ENV CRA_PROFILE_PHOTOS_DIR=/data/photos
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/backend.jar"]
