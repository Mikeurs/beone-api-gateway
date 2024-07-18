FROM gitlab-ea.beigenecorp.net:5050/dsoe_si/packages_repository/beone-maven-17 AS MAVEN_BUILD
ARG SPRING_ACTIVE_PROFILE
MAINTAINER lin1.ma@beigene.com
COPY pom.xml /build/
COPY src /build/src/

WORKDIR /build/

RUN mvn clean package -Dmaven.test.skip=true
FROM amazoncorretto:17.0.12-alpine
WORKDIR /app
FROM MAVEN_BUILD as build_path
COPY build_path/build/target/*.jar /app/app.jar
ENV SPRING_ACTIVE_PROFILE=$SPRING_ACTIVE_PROFILE
EXPOSE 80
ENTRYPOINT ["java", "-jar", "-server", "-Dspring.active.profile=${SPRING_ACTIVE_PROFILE}" "app.jar"]