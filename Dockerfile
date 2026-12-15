# ============================================================
# Stage 1 (builder): fetch Vitro / VIVO and build with Maven.
# SRC_TAG: Branch or tag: main, rel-*-maint or vivo-1.1*
# ============================================================
FROM maven:3.9-eclipse-temurin-11 AS builder

RUN apt-get update \
    && apt-get install -y --no-install-recommends git curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /build

ARG SRC_TAG=main

RUN set -e; \
    VITRO_TAG=$(echo "$SRC_TAG" | sed 's/^vivo-/vitro-/'); \
    mkdir -p /build/VIVO /build/Vitro; \
    case "$SRC_TAG" in \
      main|rel-*-maint) \
        git clone --depth 1 --branch "$VITRO_TAG" https://github.com/vivo-project/Vitro.git /build/Vitro; \
        git clone --depth 1 --branch "$SRC_TAG" https://github.com/vivo-project/VIVO.git /build/VIVO ;; \
      vivo-1.1*) \
        curl -sfL "https://api.github.com/repos/vivo-project/Vitro/tarball/$VITRO_TAG" | tar -xz --strip-components=1 -C /build/Vitro; \
        curl -sfL "https://api.github.com/repos/vivo-project/VIVO/tarball/$SRC_TAG" | tar -xz --strip-components=1 -C /build/VIVO ;; \
      *) echo "Unknown SRC_TAG: $SRC_TAG" >&2; exit 1 ;; \
    esac

WORKDIR /build/VIVO

RUN --mount=type=cache,target=/root/.m2 \
    mvn clean install -Dvivo-dir=/usr/local/vivo/home -Dapp-name=vivo -Ddefault-theme=wilma

# ============================================================
# Stage 2 (runtime): run the built web app on Tomcat 9,Java 11.
# ============================================================
FROM tomcat:9-jdk11-temurin

RUN apt-get update \
    && apt-get install -y --no-install-recommends git ca-certificates \
    && rm -rf /var/lib/apt/lists/*

ARG TDB_FILE_MODE=direct
ARG VIVO_HOME=/usr/local/vivo/home
ARG JAVA_OPTS="-Xmx2g"

ENV TDB_FILE_MODE=${TDB_FILE_MODE}
ENV VIVO_HOME=${VIVO_HOME}
ENV JAVA_OPTS="${JAVA_OPTS} -Dtdb:fileMode=${TDB_FILE_MODE}"

RUN mkdir -p "${VIVO_HOME}"
RUN mkdir /vivo-artifacts

VOLUME ${VIVO_HOME}

COPY --from=builder /build/VIVO/home/src/main/resources/config /vivo-artifacts/home/config
COPY --from=builder /build/VIVO/installer/webapp/target/vivo.war /usr/local/tomcat/webapps/ROOT.war
COPY --from=builder /build/VIVO/start.sh /start.sh

EXPOSE 8080

CMD ["/bin/bash", "/start.sh"]
