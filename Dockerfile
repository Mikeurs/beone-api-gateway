FROM gitlab-ea.beigenecorp.net:5050/dsoe_si/packages_repository/beone-maven-17 AS MAVEN_BUILD

ARG REPOSITORY_TOKEN

ENV GITLAB-PACKAGE-REGISTRY-PASSWORD $REPOSITORY_TOKEN

WORKDIR /build/
COPY . .

RUN mvn clean package -Dmaven.test.skip=true -s ci_settings.xml
FROM amazoncorretto:17
WORKDIR /app
COPY --from=0 /build/target/*.jar /app/app.jar
ENV SPRING_ACTIVE_PROFILE=k8s

EXPOSE 8080
ENTRYPOINT ["java","-jar","-server", "app.jar", "--spring.profiles.active=${SPRING_ACTIVE_PROFILE}", "spring.config.additional-location=optional:file:/app/config/"]