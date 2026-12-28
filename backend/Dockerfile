# Build:  docker build -t placement-backend backend
# Every setting comes from environment variables, see docs/DEPLOYMENT.md. The image contains no secrets.

FROM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /build
# Google's copy of Maven Central. Central itself often refuses the shared servers of Render with status 429.
RUN printf '%s' '<settings><mirrors><mirror><id>google-maven-central</id><mirrorOf>central</mirrorOf>' \
    '<url>https://maven-central.storage-download.googleapis.com/maven2/</url></mirror></mirrors></settings>' \
    > "$MAVEN_HOME/conf/settings.xml"
COPY pom.xml .
# A separate step, so that a change in the code does not download everything again.
RUN mvn -B -q dependency:go-offline
COPY src src
# The tests need a PostgreSQL server and run in GitHub Actions.
RUN mvn -B -q -Dmaven.test.skip=true package
# Unpacked libraries load faster than libraries inside a jar.
RUN java -Djarmode=tools -jar target/placement-*.jar extract --destination /app --application-filename app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --no-create-home placement
WORKDIR /app
COPY --from=build /app .

# The application sets its time zone itself. This one is for the times in the log.
ENV TZ=Asia/Kolkata
ENV SPRING_PROFILES_ACTIVE=prod
# For a server with 512 MB and a small part of a processor: a limited heap, and a faster start.
ENV JAVA_TOOL_OPTIONS="-Xmx224m -Xss512k -XX:MaxMetaspaceSize=176m -XX:ReservedCodeCacheSize=48m -XX:+UseSerialGC -XX:TieredStopAtLevel=1"

# Starts once without a database and keeps the loaded classes in app.jsa. Later starts then need about 40 % less
# processor time. The values are placeholders for this step only. Java ignores the file if it does not fit.
RUN DB_URL=jdbc:postgresql://127.0.0.1:1/none DB_USERNAME=none DB_PASSWORD=none JWT_SECRET="$(head -c 48 /dev/urandom | base64 -w0)" \
    FRONTEND_BASE_URL=http://localhost CORS_ALLOWED_ORIGINS=http://localhost MAIL_PROVIDER=smtp MAIL_FROM=none@example.com \
    STORAGE_TYPE=local STORAGE_DIRECTORY=/tmp/storage FLYWAY_ENABLED=false \
    java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
      -Dspring.jpa.hibernate.ddl-auto=none -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
      -Dspring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect -jar app.jar > /dev/null \
    && chmod a+r app.jsa && rm -rf /tmp/storage

USER placement
EXPOSE 8080
# This form gives the stop signal to Java, so running requests can finish.
ENTRYPOINT ["java", "-XX:SharedArchiveFile=app.jsa", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
