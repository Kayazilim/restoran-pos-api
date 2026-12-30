# ---- 1. aşama: derleme ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# Windows'ta CRLF ile kaydedilmiş olsa bile mvnw'nin çalışması için satır sonlarını düzelt
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src/ src/
RUN ./mvnw -B -q package -DskipTests

# ---- 2. aşama: çalıştırma ----
FROM eclipse-temurin:21-jre
WORKDIR /app
# curl: compose'taki HEALTHCHECK için
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
RUN groupadd --system pos && useradd --system --gid pos --home /app pos
# İmzalama anahtarı burada tutulur; volume bağlanınca da pos kullanıcısı yazabilsin.
RUN mkdir -p /app/keys && chown pos:pos /app/keys && chmod 700 /app/keys

COPY --from=build /workspace/target/restoran-kimlik-*.jar /app/app.jar

USER pos
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
