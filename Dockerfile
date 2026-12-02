# ==========================================
# Stage 1: Build Cottage Booking
# ==========================================
FROM maven:3.9-eclipse-temurin-25 AS build-booking

WORKDIR /workspace

COPY cottage-booking/pom.xml ./
COPY cottage-booking/src ./src

RUN mvn -B -ntp clean package


# ==========================================
# Stage 2: Build Cottage Booking SSWAP
# ==========================================
FROM maven:3.9-eclipse-temurin-25 AS build-sswap

WORKDIR /workspace

COPY cottage-booking-sswap/pom.xml ./
COPY cottage-booking-sswap/src ./src

RUN mvn -B -ntp clean package


# ==========================================
# Stage 3: Build Cottage Booking Mediator
# ==========================================
FROM maven:3.9-eclipse-temurin-25 AS build-mediator

WORKDIR /workspace

COPY cottage-booking-mediator/pom.xml ./
COPY cottage-booking-mediator/src ./src

RUN mvn -B -ntp clean package


# ==========================================
# Stage 3b: Build fake remote service (Task 8, imitates Group 06)
# ==========================================
FROM maven:3.9-eclipse-temurin-25 AS build-fake

WORKDIR /workspace

COPY fake-cottage-service/pom.xml ./
COPY fake-cottage-service/src ./src

RUN mvn -B -ntp clean package


# ==========================================
# Stage 4: Export WAR files
# ==========================================
FROM scratch AS export-war

COPY --from=build-booking \
    /workspace/target/cottage-booking.war \
    /cottage-booking/target/cottage-booking.war

COPY --from=build-sswap \
    /workspace/target/cottage-booking-sswap.war \
    /cottage-booking-sswap/target/cottage-booking-sswap.war

COPY --from=build-mediator \
    /workspace/target/cottage-booking-mediator.war \
    /cottage-booking-mediator/target/cottage-booking-mediator.war

COPY --from=build-fake \
    /workspace/target/fake-cottage-service.war \
    /fake-cottage-service/target/fake-cottage-service.war


# ==========================================
# Stage 5: Run all applications on Tomcat 11
# ==========================================
FROM tomcat:11.0-jdk25-temurin

# Deploy Cottage Booking
COPY --from=build-booking \
    /workspace/target/cottage-booking.war \
    /usr/local/tomcat/webapps/cottage-booking.war

# Deploy Cottage Booking SSWAP
COPY --from=build-sswap \
    /workspace/target/cottage-booking-sswap.war \
    /usr/local/tomcat/webapps/cottage-booking-sswap.war

# Deploy Cottage Booking Mediator
COPY --from=build-mediator \
    /workspace/target/cottage-booking-mediator.war \
    /usr/local/tomcat/webapps/cottage-booking-mediator.war

# Deploy fake remote service (Task 8)
COPY --from=build-fake \
    /workspace/target/fake-cottage-service.war \
    /usr/local/tomcat/webapps/fake-cottage-service.war

# Task 8: saved ontology alignments (mounted to ./alignments by docker-compose)
ENV ALIGNMENT_DIR=/usr/local/tomcat/alignments
RUN mkdir -p /usr/local/tomcat/alignments

EXPOSE 8080

CMD ["catalina.sh", "run"]
