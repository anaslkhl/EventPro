
# ==========================================
# STAGE 1: BUILD
# ==========================================
FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /app

# Copy Maven configuration
COPY pom.xml .

# Download dependencies
RUN mvn -B dependency:go-offline

# Copy source code
COPY src ./src

# Build executable WAR
RUN mvn -B clean package -DskipTests \
    && cp target/*.war app.war


# ==========================================
# STAGE 2: RUNTIME
# ==========================================
FROM eclipse-temurin:17-jre

WORKDIR /app

# Copy executable WAR from build stage
COPY --from=build /app/app.war app.war

# Spring Boot port
EXPOSE 8080

# Start application
ENTRYPOINT ["java", "-jar", "app.war"]
