FROM tomcat:9-jdk11-temurin

RUN apt-get update \
    && apt-get install -y --no-install-recommends git ca-certificates \
    && rm -rf /var/lib/apt/lists/*

ARG TDB_FILE_MODE=direct
ARG VIVO_HOME=/usr/local/vivo/home

ENV JAVA_OPTS="${JAVA_OPTS} -Dtdb:fileMode=${TDB_FILE_MODE}"
ENV VIVO_HOME=${VIVO_HOME}

RUN mkdir -p "${VIVO_HOME}"
RUN mkdir /vivo-artifacts

VOLUME ${VIVO_HOME}

# Copy VIVO home onto image for backup, initialization, and reset
COPY ./home/src/main/resources/config /vivo-artifacts/home/config
COPY ./installer/webapp/target/vivo.war /usr/local/tomcat/webapps/ROOT.war

COPY start.sh /start.sh

EXPOSE 8080

CMD ["/bin/bash", "/start.sh"]
