FROM eclipse-temurin:21-jre

WORKDIR /srv

COPY target/*.jar /srv/service.jar

CMD ["java", "-jar", "/srv/service.jar"]
