# --- etap 1: budowanie jara ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Najpierw same zależności: zmiana w src/ nie wymusza ich ponownego pobierania (cache warstwy)
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Testy pomijamy: integracyjne potrzebują Dockera (Testcontainers), uruchamiaj je lokalnie: mvnw test
RUN mvn -B -q package -DskipTests

# --- etap 2: obraz uruchomieniowy (sam JRE, bez Mavena i kodu źródłowego) ---
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S app && adduser -S app -G app
COPY --from=build /app/target/*.jar app.jar
USER app

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
