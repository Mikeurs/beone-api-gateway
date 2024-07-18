FROM gitlab-ea.beigenecorp.net:5050/dsoe_si/packages_repository/beone-maven-17 AS MAVEN_BUILD
ARG SPRING_ACTIVE_PROFILE
MAINTAINER lin1.ma@beigene.com
COPY pom.xml /build/
COPY src /build/src/

WORKDIR /build/

RUN mvn clean package -Dspring.profiles.active=$SPRING_ACTIVE_PROFILE -Dmaven.test.skip=true
FROM amazoncorretto:17.0.12-alpine
WORKDIR /app
COPY --from=MAVEN_BUILD/build/target/*.jar /app/app.jar
EXPOSE 80
ENTRYPOINT ["java", "-jar", "-server", "appdemo.jar"]