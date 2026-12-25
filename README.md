# VIVO: Connect, Share, Discover

[![Build](https://github.com/vivo-project/VIVO/workflows/Build/badge.svg)](https://github.com/vivo-project/VIVO/actions?query=workflow%3ABuild) [![Deploy](https://github.com/vivo-project/VIVO/workflows/Deploy/badge.svg)](https://github.com/vivo-project/VIVO/actions?query=workflow%3ADeploy) [![DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.2639714.svg)](https://doi.org/10.5281/zenodo.2639713)

VIVO is an open source semantic web tool for research discovery -- finding people and the research they do.

VIVO supports editing, searching, browsing and visualizing research activity in order to discover people, programs, 
facilities, funding, scholarly works and events. VIVO's search returns results faceted by type for rapid retrieval of 
desired information across disciplines.

## Resources

### VIVO Project web site
[https://vivo.lyrasis.org/](https://vivo.lyrasis.org/)

### VIVO Project Wiki
https://wiki.lyrasis.org/display/VIVO/

### Installation Instructions

Installation instructions for all releases can be found at this location on the wiki:  
https://wiki.lyrasis.org/display/VIVODOC/All+Documentation

When you select the wiki pages for technical documentation for the release you would like to install at https://wiki.lyrasis.org/display/VIVODOC/All+Documentation, please open the Installing VIVO section and follow the instructions. 

## Docker

VIVO docker container is available at [vivoweb/vivo](https://hub.docker.com/repository/docker/vivoweb/vivo) with accompanying [vivoweb/vivo-solr](https://hub.docker.com/repository/docker/vivoweb/vivo-solr). These can be used independently or with docker-compose.

### Variables

| Variable                  | Description                                                                                                                                                                    | Default                                         | 
|---------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------|
| SOLR_RESET_CORE           | Convenience to reset VIVO Solr core when starting container. **Caution**, will require complete reindex.                                                                       | false                                           |
| SOLR_VERBOSE              | Increase log verbosity.                                                                                                                                                        | no                                              |
| SOLR_HOST_PORT            | Host port binding for solr service port mapping.                                                                                                                               | 8983                                            |
| SOLR_CONTAINER_PORT       | Container port binding for solr service port mapping.                                                                                                                          | 8983                                            |
| SOLR_CORES                | Solr cores data directories on your host machine which will mount to volume in docker container. Set this environment variable to persist your Solr data on your host machine. | ./vivo-cores                                    |
| VIVO_RESET_HOME           | Convenience to reset VIVO home when starting container. **Caution**, will delete local configuration, content, and configuration model.                                        | false                                           |
| VIVO_VERBOSE              | Increase log verbosity.                                                                                                                                                        | no                                              |
| VIVO_TDB_FILE_MODE        | TDB file mode. See https://jena.apache.org/documentation/tdb/configuration.html#file-access-mode.                                                                              | direct                                          |
| VIVO_HOST_VIVO_HOME       | VIVO home directory on your host machine which will mount to volume in docker container. Set this environment variable to persist your VIVO data on your host machine.         | ./vivo-home                                     |
| VIVO_CONTAINER_VIVO_HOME  | VIVO home directory within the container.                                                                                                                                      | /usr/local/vivo/home                            |
| VIVO_HOST_PORT            | Host port binding for VIVO Tomcat service port mapping.                                                                                                                        | 8080                                            |
| VIVO_CONTAINER_PORT       | Container port binding for VIVO Tomcat service port mapping.                                                                                                                   | 8080                                            |
| JOAI_HOST_PORT            |                                                                                                                                                                                | 8082                                            |
| JOAI_CONTAINER_PORT       |                                                                                                                                                                                | 8080                                            |
| JOAI_HOST_HTTPS_PORT      |                                                                                                                                                                                | 8084                                            |
| JOAI_CONTAINER_HTTPS_PORT |                                                                                                                                                                                | 8443                                            |
| JOAI_CONFIG_HOME          |                                                                                                                                                                                | joai-config                                     |
| JOAI_DATA_HOME            |                                                                                                                                                                                | joai-data                                       |
| TOMCAT_CONTEXT_PATH       | Tomcat webapp context path.                                                                                                                                                    | ROOT                                            |
| ROOT_USER_ADDRESS         | Root user email address.                                                                                                                                                       | vivo_root@mydomain.edu                          |
| DEFAULT_NAMESPACE         | Default namespace.                                                                                                                                                             | http://vivo.mydomain.edu/individual/            |
| SEARCH_ENGINE_TYPE        | Search engine type (solr/elasticsearch/opensearch).                                                                                                                            | solr                                            |
| SEARCH_ENGINE_URL         | VIVO Solr/ElasticSearch/OpenSearch URL.                                                                                                                                        | http://vivo-solr:8983/solr/vivocore             |
| SEARCH_ENGINE_USERNAME    | VIVO Solr/ElasticSearch/OpenSearch username.                                                                                                                                   |                                                 |
| SEARCH_ENGINE_PASSWORD    | VIVO Solr/ElasticSearch/OpenSearch password.                                                                                                                                   |                                                 |
| SELF_ID_MATCHING_PROPERTY | Individual property associated with user account.                                                                                                                              |                                                 |
| EMAIL_SMTP_HOST           | Email SMTP host.                                                                                                                                                               |                                                 |
| EMAIL_PORT                | Email server port.                                                                                                                                                             |                                                 |
| EMAIL_USERNAME            | Email server username.                                                                                                                                                         |                                                 |
| EMAIL_PASSWORD            | Email server password.                                                                                                                                                         |                                                 |
| EMAIL_REPLY_TO            | Reply to email address.                                                                                                                                                        |                                                 |
| LANGUAGE_FILTER_ENABLED   | Enable language filter to respect browser Accept-Language header.                                                                                                              |                                                 |
| FORCE_LOCALE              | Ignore browser Accept-Language header.                                                                                                                                         |                                                 |
| SELECTABLE_LOCALES        | Selectable locales.                                                                                                                                                            | en_US                                           |
| LOAD_SAMPLE_DATA          | Load sample data.                                                                                                                                                              | false                                           |
| SAMPLE_DATA_REPO_URL      | Sample data GitHub repository.                                                                                                                                                 | https://github.com/vivo-project/sample-data.git |
| SAMPLE_DATA_BRANCH        | Sample data GitHub repository branch.                                                                                                                                          | main                                            |
| SAMPLE_DATA_DIRECTORY     | Sample data directory.                                                                                                                                                         | openvivo                                        |
| RECONFIGURE               | Whether to update runtime properties and application setup.                                                                                                                    | false                                           |
| VIVO_DOCKER_TAG           | Determines which image is pulled from https://hub.docker.com/r/vivoweb/vivo. (development, latest, vivo-1.15.0, etc.)                                                          | latest                                          |

### Branch and release tag vs Docker tag
| Branch / Release | Docker tag |
| ---------------- | ----------- |
| `main` | `development` |
| `vivo-1.16.1` | `latest` |
| `vivo-1.1*` | `vivo-1.1*` |

### Deploy with Dockerfile
- create a directory where your persistent directories `vivo-cores` and `vivo-home`) will reside
- copy `Dockerfile` to this directory
- open a terminal in this directory
- build image by running `docker build --build-arg SRC_TAG=<source-tag> -t local/vivo:<source-tag> .`
  - source-tag: this is the branch or tag on github, e.g. main (branch), vivo-1.16.1 (release tag)
  - this will create the image `vivoweb/vivo:local`
- pull vivo-solr from Docker Hub by running `docker pull vivoweb/vivo-solr:latest`
- list images by running `docker image ls`
- create containers by running the commands below
  ```bash
  # create docker network vivoweb
  docker network create vivoweb
     
  # create vivo-solr container
  docker run -d --name vivo-solr \
    -p 8983:8983 \
    --network vivoweb \
    --mount type=bind,source="$(pwd)/solr-cores",target=/var/solr \
    vivoweb/vivo-solr:latest
      
  # create vivo container
  docker run -d --name vivo \
    -p 8080:8080 \
    -e SEARCH_ENGINE_TYPE=solr \
    -e SEARCH_ENGINE_URL=http://vivo-solr:8983/solr/vivocore \
    --network vivoweb \
    --mount type=bind,source="$(pwd)/vivo-home",target=/usr/local/vivo/home \
    local/vivo:<source-tag>
  ```

### Deploy with docker-compose.yml
- create a directory where your persistent directories `vivo-cores` and `vivo-home`) will reside
- copy `docker-compose.yml` to this directory
- copy `.env`  to this directory and change values in `.env` as needed
- run `VIVO_DOCKER_TAG=latest docker compose up -d`; this will:
  - pull the images from Docker Hub
  - create the containers `vivo` and `vivo-solr`
  - create the directory `vivo-home` and mount to `/usr/local/vivo/home` in container `vivo`
  - create the directory `vivo-cores` and mounted to `/var/solr` in container `vivo-solr`
  - start the containers `vivo-solr` and `vivo`

## Community
There are several ways to contact and join the VIVO community. All of them are listed at [https://vivoweb.org/contact/](https://vivoweb.org/contact/).

## Contributing Code
If you would like to contribute code to the VIVO project, please read instructions at [this page](https://github.com/vivo-project/VIVO/wiki/Development-Processes#process-for-suggesting-contribution).  Contributors welcome!

## Security
Please consult [SECURITY.md](SECURITY.md) for reporting of vulnerabilities.

## Citing VIVO
If you are using VIVO in your publications or projects, please cite the software paper in the Journal of Open Source Software:

* Conlon et al., (2019). VIVO: a system for research discovery. Journal of Open Source Software, 4(39), 1182, https://doi.org/10.21105/joss.01182

### BibTeX
```tex
@article{Conlon2019,
  doi = {10.21105/joss.01182},
  url = {https://doi.org/10.21105/joss.01182},
  year = {2019},
  publisher = {The Open Journal},
  volume = {4},
  number = {39},
  pages = {1182},
  author = {Michael Conlon and Andrew Woods and Graham Triggs and Ralph O'Flinn and Muhammad Javed and Jim Blake and Benjamin Gross and Qazi Asim Ijaz Ahmad and Sabih Ali and Martin Barber and Don Elsborg and Kitio Fofack and Christian Hauschke and Violeta Ilik and Huda Khan and Ted Lawless and Jacob Levernier and Brian Lowe and Jose Martin and Steve McKay and Simon Porter and Tatiana Walther and Marijane White and Stefan Wolff and Rebecca Younes},
  title = {{VIVO}: a system for research discovery},
  journal = {Journal of Open Source Software}
}
