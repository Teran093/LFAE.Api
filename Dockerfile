# Builds the API as a GraalVM native image for Cloud Run. No GraalVM needed on the machine:
#   docker build -t lfae-api .
# The first build takes several minutes; Maven's downloads are cached for the next ones.

# Stage 1: compile the native binary.
FROM ghcr.io/graalvm/native-image-community:25 AS build
# The Maven wrapper downloads Maven as a .zip, and this image has no unzip.
RUN microdnf install -y unzip && microdnf clean all
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/main/ src/main/
# Tests need PostgreSQL, so they run outside the image (locally and in the deploy Action).
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw --batch-mode --no-transfer-progress -Pnative -DskipTests native:compile

# Stage 2: a small image with only the binary. Distroless has no shell or package manager,
# so there is little to attack. Debian 13's glibc (2.41) is at least the builder's (2.39).
FROM gcr.io/distroless/base-debian13:nonroot
WORKDIR /app
COPY --from=build /workspace/target/lfae-api ./lfae-api
# Cloud Run sends requests to $PORT (8080 unless it says otherwise).
EXPOSE 8080
ENTRYPOINT ["/app/lfae-api"]
