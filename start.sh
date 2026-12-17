#!/bin/bash

set -e

# allow easier debugging with `docker run -e VERBOSE=yes`
if [[ "$VERBOSE" == "yes" ]]; then
  set -x
else
  echo "Using VERBOSE = no (yes/no)"
fi

# variables
declare -r VIVO_HOME=${VIVO_HOME:-/usr/local/vivo/home}
declare -r CATALINA_HOME=${CATALINA_HOME:-/usr/local/tomcat}
declare -r TOMCAT_CONTEXT_PATH=${TOMCAT_CONTEXT_PATH:-ROOT}
declare -r TOMCAT_CONTEXT_MARKER="$CATALINA_HOME/webapps/.war-deployed"
declare -r RUNTIME_PROPERTIES="$VIVO_HOME/config/runtime.properties"
declare -r APPLICATION_SETUP="$VIVO_HOME/config/applicationSetup.n3"

# VIVO_HOME must exist
if [[ ! -d "$VIVO_HOME" ]]; then
  echo "ERROR: VIVO_HOME = '$VIVO_HOME' is not a valid directory"
  exit 1
fi

# CATALINA_HOME must exist
if [[ ! -d "$CATALINA_HOME" ]]; then
  echo "ERROR: CATALINA_HOME = '$CATALINA_HOME' is not a valid directory"
  exit 1
fi

# allow easier reset home with `docker run -e RESET_HOME=true`
# WARNING: setting will clean VIVO_HOME on every container start
if [[ "$RESET_HOME" == "true" ]]; then
  echo "Clearing $VIVO_HOME RESET_HOME = '$RESET_HOME'"
  if ! find "$VIVO_HOME" -mindepth 1 -delete; then
    echo "ERROR: Clearing $VIVO_HOME failed RESET_HOME = '$RESET_HOME' (true/false)"
    exit 1
  fi
else
  echo "Using existing $VIVO_HOME: RESET_HOME = '$RESET_HOME' (true/false)"
fi

# copy home config if not exists
if [[ ! -d "$VIVO_HOME/config" ]]; then
  echo "Copying /vivo-artifacts/home/config to $VIVO_HOME/config"
  if ! cp -r "/vivo-artifacts/home/config" "$VIVO_HOME/config"; then
    echo "ERROR: Copying /vivo-artifacts/home/config $VIVO_HOME/config failed"
    exit 1
  fi
else
  echo "Using existing $VIVO_HOME/config"
fi

# helper function to copy configuration file from template
# $1 NAME CONFIGURATION FILE
function_copy_from_template() {
  local file="$1"

  if [[ ! -f "$VIVO_HOME/config/example.$file" ]]; then
    echo "ERROR: $VIVO_HOME/config/example.$file doesn't exist"
    return 1
  else
    if ! cp "$VIVO_HOME/config/example.$file" "$VIVO_HOME/config/$file"; then
      echo "ERROR: Failed copying $VIVO_HOME/config/example.$file to $VIVO_HOME/config/$file"
      return 1
    fi
  fi
}

# copy runtime.properties if it does not exist
if [[ ! -f "$RUNTIME_PROPERTIES" ]]; then
  echo "Copying $VIVO_HOME/config/example.runtime.properties to runtime.properties (doesn't exist yet)"
  ! function_copy_from_template "runtime.properties" && exit 1
else
  echo "Using existing $RUNTIME_PROPERTIES"
fi

# copy applicationSetup.n3 if it does not exist
if [[ ! -f "$APPLICATION_SETUP" ]]; then
  echo "Copying $VIVO_HOME/config/example.applicationSetup.n3 to applicationSetup.n3 (doesn't exist yet)"
  ! function_copy_from_template "applicationSetup.n3" && exit 1
else
  echo "Using existing $APPLICATION_SETUP"
fi

# copy applicationSetup.n3/runtime.properties if RECONFIGURE = true
if [[ "$RECONFIGURE" == "true" ]]; then
  echo "Copying example.runtime.properties to runtime.properties RECONFIGURE = 'true' (true/false)"
  ! function_copy_from_template "runtime.properties" && exit 1
  echo "Copying example.applicationSetup.n3 to applicationSetup.n3 for RECONFIGURE = 'true' (true/false)"
  ! function_copy_from_template "applicationSetup.n3" && exit 1
else
  echo "Using existing applicationSetup.n3 and runtime.properties RECONFIGURE = '$RECONFIGURE' (true/false)"
fi

# check requirements to set SEARCH_ENGINE_TYPE and SEARCH_ENGINE_URL
# $1 SEARCH_ENGINE_TYPE
# $2 SEARCH_ENGINE_URL
function_check_requirements_search_engine() {
  local engine="$1"
  local url="$2"

  if [[ -n "$engine" && -n "$url" && "$engine" =~ ^(solr|elasticsearch|opensearch)$ ]]; then
    return 0
  fi

  if [[ -z "$engine" || ! "$engine" =~ ^(solr|elasticsearch|opensearch)$ ]]; then
    echo "ERROR: Invalid SEARCH_ENGINE_TYPE = '$engine' (solr/elasticsearch/opensearch)"
  fi

  if [[ -z "$url" ]]; then
    echo "ERROR: SEARCH_ENGINE_URL can't be empty"
  fi

  return 1
}

# update SEARCH_ENGINE_TYPE in applicationSetup.n3
# $1 APPLICATION_SETUP
# $2 SEARCH_ENGINE_TYPE
# $3 SEARCH_ENGINE_URL
function_update_search_engine_type() {
  local file="$1"
  local engine="$2"
  local url="$3"

  local -a sed_args
  local -a elastic_sed_args
  local -a open_sed_args

  echo "Configuring applicationSetup.n3 with SEARCH_ENGINE_TYPE = '$engine'"

  # set to Solr
  sed_args=(
    -e '/^[[:blank:]]*#/!s/:elasticSearchEngine/:solrSearchEngine/g'
    -e '/^[[:blank:]]*#/!s/vitroWebapp:searchengine\.elasticsearch\.ElasticSearchEngine/vitroWebapp:searchengine\.solr\.SolrSearchEngine/g'
  )

  # ElasticSearch
  elastic_sed_args=(
    -e '/^[[:blank:]]*#/!s/:solrSearchEngine/:elasticSearchEngine/g'
    -e '/^[[:blank:]]*#/!s/vitroWebapp:searchengine\.solr\.SolrSearchEngine/vitroWebapp:searchengine\.elasticsearch\.ElasticSearchEngine/g'
  )

  # OpenSearch
  open_sed_args=("${elastic_sed_args[@]}")

  # append the search-engine-specific conversions
  case "$engine" in
    elasticsearch) sed_args+=("${elastic_sed_args[@]}") ;;
    opensearch)    sed_args+=("${open_sed_args[@]}") ;;
  esac

  if ! sed -i.bak "${sed_args[@]}" "$file"; then
    echo "ERROR: Failed updating $file with SEARCH_ENGINE_TYPE = '$engine'"
    return 1
  fi

  echo "Successfully updated $file SEARCH_ENGINE_TYPE = '$engine'"

  return 0
}
if [[ -n "$SEARCH_ENGINE_TYPE" || -n "$SEARCH_ENGINE_URL" ]]; then
  if ! function_check_requirements_search_engine \
         "$SEARCH_ENGINE_TYPE" \
         "$SEARCH_ENGINE_URL"; then
    exit 1
  fi
  if ! function_update_search_engine_type \
         "$APPLICATION_SETUP" \
         "$SEARCH_ENGINE_TYPE" \
         "$SEARCH_ENGINE_URL"; then
    exit 1
  fi
else
  echo "Using existing SEARCH_ENGINE_TYPE"
fi

declare -A ENV_VARS_RUNTIME_PROPERTIES=(
  [SEARCH_ENGINE_URL]=vitro.local.searchengine.url
  [SEARCH_ENGINE_USERNAME]=vitro.local.searchengine.username
  [SEARCH_ENGINE_PASSWORD]=vitro.local.searchengine.password
  [EMAIL_SMTP_HOST]=email.smtpHost
  [EMAIL_PORT]=email.port
  [EMAIL_REPLY_TO]=email.replyTo
  [EMAIL_USERNAME]=email.username
  [EMAIL_PASSWORD]=email.password
  [ROOT_USER_ADDRESS]=rootUser.emailAddress
  [DEFAULT_NAMESPACE]=Vitro.defaultNamespace
  [SELF_ID_MATCHING_PROPERTY]=selfEditing.idMatchingProperty
  [SELECTABLE_LOCALES]=languages.selectableLocales
  [LANGUAGE_FILTER_ENABLED]=RDFService.languageFilter
  [FORCE_LOCALE]=languages.forceLocale
)
# update properties in runtime.properties
# $1 RUNTIME_PROPERTIES
# $2 SEARCH_ENGINE_TYPE
# $3 SEARCH_ENGINE_URL
# $4 ENV_VARS_RUNTIME_PROPERTIES (var name as string)
function_update_runtime_properties() {
  local file="$1"
  local engine="$2"
  local url="$3"
  local -n vars="$4"

  local env_name property value value_log
  local property_regex value_escaped property_escaped
  local -A update_list
  local -a update_args
  local -A append_args
  local append_args_string
  local match_regex

  # prepare property value pairs
  for env_name in "${!vars[@]}"; do
    property=${vars["$env_name"]}
    value=${!env_name:-}
    value_log="$value"
    [[ "$env_name" == *PASSWORD* ]] && value_log="***MASKED***"

    if [[ -z "$value" ]]; then
      echo "Using existing $env_name: $property"
      continue
    elif [[ $value == *$'\n'* ]]; then
      echo "ERROR: Newlines not allowed, using existing $env_name: $property"
      continue
    elif [[ "$env_name" == "LANGUAGE_FILTER_ENABLED" ]]; then
      if [[ "$value" != "true" && "$value" != "false" ]]; then
        echo "ERROR: Invalid $env_name: $property = '$value_log' ($env_name: true/false)"
        continue
      fi
    elif [[ "$env_name" == "SEARCH_ENGINE_URL" ]]; then
      ! function_check_requirements_search_engine "$engine" "$url" && return 1
      [[ "$engine" == "solr" ]] && property="vitro.local.solr.url"
    fi
    echo "Added to update queue: $env_name: $property = '$value_log'"
    update_list["$property"]="$value"
  done

  # prepare sed replacements
  for property in "${!update_list[@]}"; do
    value="${update_list[$property]}"

    # skip if value is empty
    [ -z "$value" ] && continue

    # escape property ( \ . [ ] * ^ $ | )
    property_regex=${property//\\/\\\\}
    property_regex=${property_regex//./\\.}
    property_regex=${property_regex//\[/\\[}
    property_regex=${property_regex//\]/\\]}
    property_regex=${property_regex//\*/\\*}
    property_regex=${property_regex//\^/\\^}
    property_regex=${property_regex//\$/\\$}
    property_regex=${property_regex//|/\\|}

    # escape property for replacement ( \ & | )
    property_escaped=${property//\\/\\\\}
    property_escaped=${property_escaped//&/\\&}
    property_escaped=${property_escaped//|/\\|}

    # escape value for replacement ( \ & | )
    value_escaped=${value//\\/\\\\}
    value_escaped=${value_escaped//&/\\&}
    value_escaped=${value_escaped//|/\\|}

    # check if property exists in file > update or add
    match_regex="^[#[:blank:]]*${property_regex}[[:blank:]]*=[[:blank:]]*.*\$"
    if grep -q "$match_regex" "$file"; then
      update_args+=(-e "s|${match_regex}|${property_escaped} = ${value_escaped}|" )
    else
      append_args["$property"]="$value"
    fi
  done

  # return if nothing to update
  [[ ${#update_args[@]} == 0 && ${#append_args[@]} == 0 ]] && return 0

  # make backup of file
  cp "$file" "$file.bak" || return 1

  # update existing properties in file
  if [[ ${#update_args[@]} != 0 ]]; then
    if ! sed -i "${update_args[@]}" "$file"; then
      echo "ERROR: Failed to update existing properties in $file"
      return 1
    fi
  fi

  # append new properties in file
  if [[ ${#append_args[@]} != 0 ]]; then
    for property in "${!append_args[@]}"; do
      append_args_string+=$'\n'"$property = ${append_args[$property]}"
    done
    if ! printf '%s\n' "$append_args_string" >> "$file"; then
      echo "ERROR: Failed to append new properties to $file"
      return 1
    fi
  fi

  echo "Successfully updated properties in runtime.properties: $(IFS=,; echo "${!update_list[*]}")"

  return 0
}
if ! function_update_runtime_properties \
       "$RUNTIME_PROPERTIES" \
       "$SEARCH_ENGINE_TYPE" \
       "$SEARCH_ENGINE_URL" \
       "ENV_VARS_RUNTIME_PROPERTIES"; then
  exit 1
fi

# check requirements for downloading sample data
# $1 SAMPLE_DATA_REPO_URL
# $2 SAMPLE_DATA_BRANCH
function_check_requirements_sample_data(){
  local url="$1"
  local branch="$2"

  if [[ -n "$url" && -n "$branch" ]]; then
    return 0
  fi

  if [[ -z "$url" ]]; then
    echo "ERROR: SAMPLE_DATA_REPO_URL can't be empty with LOAD_SAMPLE_DATA"
  fi

  if [[ -z "$branch" ]]; then
    echo "ERROR: SAMPLE_DATA_BRANCH can't be empty with LOAD_SAMPLE_DATA"
  fi

  return 1
}

# if LOAD_SAMPLE_DATA = true download sample data and add to WAR file
# $1 $SAMPLE_DATA_REPO_URL
# $2 $SAMPLE_DATA_BRANCH
# $3 SAMPLE_DATA_DIRECTORY
# $4 WAR
function_load_sample_data() {
  local url="$1"
  local branch="$2"
  local sample_dir="${3:-./}"
  local war="$4"

  local repo_clone_dir="vivo-sample-data"
  local src="$repo_clone_dir/$sample_dir"
  local war_dir="WEB-INF/resources/home-files/rdf/abox/filegraph"
  local tmp file message

  cleanup_dirs(){
    [[ -d "$repo_clone_dir" ]] && rm -rf -- "$repo_clone_dir"
    [[ -d "$tmp" ]] && rm -rf -- "$tmp"
  }

  # clone git repository
  cleanup_dirs
  if ! git clone --branch "$branch" --single-branch "$url" "$repo_clone_dir"; then
    echo "ERROR: Failed cloning repository $url"
    cleanup_dirs
    return 1
  fi

  # create temporary directories
  if ! tmp=$(mktemp -d); then
    echo "ERROR: Failed creating a temporary directory for sample data"
    return 1
  fi
  if ! mkdir -p -- "$tmp/$war_dir"; then
    echo "ERROR: Failed creating the temporary directory structure for sample data"
    cleanup_dirs
    return 1
  fi

  # copy files to staging directory
  for file in "$src"/*.rdf "$src"/*.owl "$src"/*.n3 "$src"/*.ttl "$src"/*.nt; do
    if [[ -f $file ]]; then
      cp -f -- "$file" "$tmp/$war_dir"/  || { cleanup_dirs; return 1; }
      message+="${message:+ }${file##*/}"
    fi
  done
  if [[ -z "$message" ]]; then
    echo "ERROR: Sample repository directory is empty, nothing to add to $war"
    cleanup_dirs
    return 1
  fi

  # add staged files to war
  if jar uf "$war" -C "$tmp" "$war_dir"; then
    echo "Successfully added sample data files to $war: $message"
  else
    echo "ERROR: Failed adding sample data files to $war: $message"
    cleanup_dirs
    return 1
  fi

  cleanup_dirs
  return 0
}
if [[ "$LOAD_SAMPLE_DATA" == "true" && ! -f "$TOMCAT_CONTEXT_MARKER" ]]; then
  if ! function_check_requirements_sample_data \
         "$SAMPLE_DATA_REPO_URL" \
         "$SAMPLE_DATA_BRANCH"; then
    exit 1
  else
    echo "Starting adding sample data from $SAMPLE_DATA_REPO_URL"
    if ! function_load_sample_data \
         "$SAMPLE_DATA_REPO_URL" \
         "$SAMPLE_DATA_BRANCH" \
         "$SAMPLE_DATA_DIRECTORY" \
         "$CATALINA_HOME/webapps/ROOT.war"; then
      echo "ERROR: Failed loading sample data"
      exit 1
    fi
  fi
else
  echo "Using existing data LOAD_SAMPLE_DATA = '$LOAD_SAMPLE_DATA' (true/false)"
fi

# deploy TOMCAT_CONTEXT_PATH and set TOMCAT_CONTEXT_MARKER after deployment
if [[ -f "$TOMCAT_CONTEXT_MARKER" ]]; then
  echo "Using existing TOMCAT_CONTEXT_PATH (NOTE: changing TOMCAT_CONTEXT_PATH requires a new container)"
else
  if [[ ! "$TOMCAT_CONTEXT_PATH" =~ ^[[:alnum:]_.-]+$ ]]; then
    echo "ERROR: Invalid TOMCAT_CONTEXT_PATH = '$TOMCAT_CONTEXT_PATH' (TOMCAT_CONTEXT_PATH: alnum _ . -)"
    exit 1
  fi
  if [[ "$TOMCAT_CONTEXT_PATH" != ROOT ]]; then
    echo "Renaming $CATALINA_HOME/webapps/ROOT.war to $TOMCAT_CONTEXT_PATH.war"
    if ! mv -T -- "$CATALINA_HOME/webapps/ROOT.war" "$CATALINA_HOME/webapps/$TOMCAT_CONTEXT_PATH.war"; then
      echo "ERROR: Failed renaming ROOT.war to $TOMCAT_CONTEXT_PATH.war"
      exit 1
    fi
  fi
  echo "Setting deployment marker $TOMCAT_CONTEXT_MARKER for TOMCAT_CONTEXT_PATH = '$TOMCAT_CONTEXT_PATH'"
  if ! touch -- "$TOMCAT_CONTEXT_MARKER"; then
    echo "ERROR: Failed creating marker $TOMCAT_CONTEXT_MARKER"
    if [[ "$TOMCAT_CONTEXT_PATH" != ROOT ]]; then
      mv -T -- "$CATALINA_HOME/webapps/$TOMCAT_CONTEXT_PATH.war" "$CATALINA_HOME/webapps/ROOT.war"
    fi
    exit 1
  fi
fi

# start tomcat in another process
exec catalina.sh run
