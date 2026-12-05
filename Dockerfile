# cms-kanban backend: Quarkus fast-jar from target/quarkus-app (build first with ./mvnw package).
# The image holds no secret; every setting comes from the environment (see deploy/docker-compose.yml).
FROM eclipse-temurin:25-jre-alpine

WORKDIR /app
RUN addgroup -S kanban && adduser -S -G kanban kanban

COPY --chown=kanban:kanban target/quarkus-app/lib/ /app/lib/
COPY --chown=kanban:kanban target/quarkus-app/*.jar /app/
COPY --chown=kanban:kanban target/quarkus-app/app/ /app/app/
COPY --chown=kanban:kanban target/quarkus-app/quarkus/ /app/quarkus/

USER kanban
EXPOSE 8081
ENV JAVA_OPTS_APPEND="-Djava.util.logging.manager=org.jboss.logmanager.LogManager"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS_APPEND -jar /app/quarkus-run.jar"]
