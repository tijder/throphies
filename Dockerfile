# syntax=docker/dockerfile:1

# --- Build stage: compile the GraalVM native image ------------------------
# The community image ships GraalVM for JDK 25 incl. `native-image`, multi-arch
# (linux/amd64 + linux/arm64). Under buildx the arm64 variant builds via QEMU.
FROM ghcr.io/graalvm/native-image-community:25 AS build

WORKDIR /build

# Copy the wrapper + build config first so dependency resolution caches as its
# own layer; source-only changes then skip the (slow) re-download.
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN chmod +x ./gradlew && ./gradlew --no-daemon dependencies > /dev/null 2>&1 || true

COPY src ./src
# nativeCompile -> build/native/nativeCompile/throphies (project name = binary).
RUN ./gradlew --no-daemon clean nativeCompile -x test

# --- Runtime stage: minimal distroless base ------------------------------
# Provides glibc + zlib that the dynamically-linked native image needs, runs as
# a non-root user, and carries no shell/package manager (small attack surface).
FROM gcr.io/distroless/base-debian13:nonroot

COPY --from=build /build/build/native/nativeCompile/throphies /app/throphies

ENTRYPOINT ["/app/throphies"]
