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

COPY --from=docker.elastic.co/observability/apm-agent-java:latest /usr/agent/elastic-apm-agent.jar /app/elastic-apm-agent.jar

EXPOSE 8080
ENTRYPOINT ["java","-javaagent:/app/elastic-apm-agent.jar","-Delastic.apm.service_name=beone-api-gateway","-Delastic.apm.application_packages=com.beigene","-Delastic.apm.server_url=http://beone-apm-server-apm-http:8200","-jar","-server", "app.jar", "--spring.profiles.active=${SPRING_ACTIVE_PROFILE}", "spring.config.additional-location=optional:file:/app/config/"]