#!/bin/bash

set -e

# allow easier debugging with `docker run -e VERBOSE=yes`
if [[ "$VERBOSE" = "yes" ]]; then
  set -x
else
  echo "Using VERBOSE = no (VERBOSE: yes/no)"
fi

# allow easier reset home with `docker run -e RESET_HOME=true`
if [[ "$RESET_HOME" = "true" ]]; then
  echo "Clearing VIVO HOME $VIVO_HOME RESET_HOME = $RESET_HOME"
  find "$VIVO_HOME" -mindepth 1 -delete
else
  echo "Using existing $VIVO_HOME (RESET_HOME: true/false)"
fi

# copy home config if not exists
if [[ ! -d "$VIVO_HOME/config" ]]; then
  echo "Copying /vivo-artifacts/home/config to $VIVO_HOME/config"
  cp -r "/vivo-artifacts/home/config" "$VIVO_HOME/config"
else
  echo "Using existing $VIVO_HOME/config"
fi

# copy runtime.properties if it does not already exist in target home directory
if [[ -f "$VIVO_HOME/config/example.runtime.properties" ]]; then
  if [[ ! -f "$VIVO_HOME/config/runtime.properties" || "$RECONFIGURE" == true ]]; then
    echo "Copying example.runtime.properties to $VIVO_HOME/config/runtime.properties"
    cp "$VIVO_HOME/config/example.runtime.properties" "$VIVO_HOME/config/runtime.properties"
  else
    echo "Using existing $VIVO_HOME/config/runtime.properties (RECONFIGURE: true/false)"
  fi
else
  echo "ERROR: $VIVO_HOME/config/example.runtime.properties doesn't exist"
fi

# copy applicationSetup.n3 if it does not already exist in target home directory
if [[ -f "$VIVO_HOME/config/example.applicationSetup.n3" ]]; then
  if [[ ! -f "$VIVO_HOME/config/applicationSetup.n3" || "$RECONFIGURE" == true ]]; then
    echo "Copying example.applicationSetup.n3 to $VIVO_HOME/config/applicationSetup.n3"
    cp "$VIVO_HOME/config/example.applicationSetup.n3" "$VIVO_HOME/config/applicationSetup.n3"
  else
    echo "Using existing $VIVO_HOME/config/applicationSetup.n3 (RECONFIGURE: true/false)"
  fi
else
  echo "ERROR: $VIVO_HOME/config/example.applicationSetup.n3 doesn't exist"
fi

# deploy TOMCAT_CONTEXT_PATH and set TOMCAT_CONTEXT_MARKER after deployment
# if LOAD_SAMPLE_DATA = true download sample data and add the WAR file
function_load_sample_data() {
  local url="$SAMPLE_DATA_REPO_URL"
  local branch="$SAMPLE_DATA_BRANCH"
  local sample_dir="${SAMPLE_DATA_DIRECTORY:-./}"
  local repo_clone_dir="vivo-sample-data"
  local src="$repo_clone_dir/$sample_dir"
  local war="$CATALINA_HOME/webapps/${TOMCAT_CONTEXT_PATH}.war"
  local war_dir="WEB-INF/resources/home-files/rdf/abox/filegraph"
  local tmp file message="" missing=false

  # check requirements
  if [[ -z "$url" ]]; then
    echo "ERROR: SAMPLE_DATA_REPO_URL can't be empty with LOAD_SAMPLE_DATA"
    missing=true
  fi
  if [[ -z "$branch" ]]; then
    echo "ERROR: SAMPLE_DATA_BRANCH can't be empty with LOAD_SAMPLE_DATA"
    missing=true
  fi
  if [[ "$missing" == true ]]; then
    return 1
  fi

  # clone git repository
  rm -rf -- "$repo_clone_dir"
  if ! git clone --branch "$branch" --single-branch "$url" "$repo_clone_dir"; then
    echo "ERROR: Failed cloning repository $url"
    rm -rf -- "$repo_clone_dir"
    return 1
  fi

  # create temporary directories
  if ! tmp=$(mktemp -d); then
    echo "ERROR: Failed creating a temporary directory for sample data"
    rm -rf -- "$tmp"
    return 1
  fi
  if ! mkdir -p -- "$tmp/$war_dir"; then
    echo "ERROR: Failed creating the temporary directory structure for sample data"
    rm -rf -- "$tmp"
    return 1
  fi

  # copy files to staging directory
  for file in "$src"/*.rdf "$src"/*.owl "$src"/*.n3 "$src"/*.ttl "$src"/*.nt; do
    if [[ -f $file ]]; then
      cp -f -- "$file" "$tmp/$war_dir"/
      message+="${message:+ }${file##*/}"
    fi
  done

  # add staged files to war
  if jar uf "$war" -C "$tmp" "$war_dir"; then
    echo "Successfully added the following files to $war: $message"
  else
    echo ""ERROR: Failed adding sample data from $url to $war""
    rm -rf -- "$tmp"
    return 1
  fi

  rm -rf -- "$tmp"
}
declare -r TOMCAT_CONTEXT_PATH=${TOMCAT_CONTEXT_PATH:-ROOT}
declare -r TOMCAT_CONTEXT_MARKER="$CATALINA_HOME/webapps/.war-deployed"
if [[ -f "$TOMCAT_CONTEXT_MARKER" ]]; then
  echo "Using existing TOMCAT_CONTEXT_PATH"
  if [[ "$LOAD_SAMPLE_DATA" == true ]]; then
    echo "Using existing data for LOAD_SAMPLE_DATA = $LOAD_SAMPLE_DATA"
  fi
elif [[ -n "$TOMCAT_CONTEXT_PATH" && "$TOMCAT_CONTEXT_PATH" =~ ^[[:alnum:]_.-]+$ ]]; then
  if [[ ! -f "$CATALINA_HOME/webapps/ROOT.war" ]]; then
    echo "ERROR: ROOT.war not found for TOMCAT_CONTEXT_PATH = $TOMCAT_CONTEXT_PATH"
    exit 1
  fi

  if [[ "$TOMCAT_CONTEXT_PATH" != ROOT ]]; then
    echo "Renaming ROOT.war to $TOMCAT_CONTEXT_PATH.war"
    if ! mv -T -- "$CATALINA_HOME/webapps/ROOT.war" "$CATALINA_HOME/webapps/$TOMCAT_CONTEXT_PATH.war"; then
      echo "ERROR: Failed renaming $CATALINA_HOME/webapps/ROOT.war to $TOMCAT_CONTEXT_PATH.war"
      exit 1
    fi
  fi

  if [[ "$LOAD_SAMPLE_DATA" == true ]]; then
    echo "Starting adding sample data from $SAMPLE_DATA_REPO_URL"
    function_load_sample_data
  else
    echo "Using existing data for LOAD_SAMPLE_DATA = $LOAD_SAMPLE_DATA"
  fi

  echo "Setting deployment marker $TOMCAT_CONTEXT_MARKER for TOMCAT_CONTEXT_PATH = $TOMCAT_CONTEXT_PATH"
  if ! touch -- "$TOMCAT_CONTEXT_MARKER"; then
    echo "ERROR: Failed creating marker $TOMCAT_CONTEXT_MARKER for TOMCAT_CONTEXT_PATH = $TOMCAT_CONTEXT_PATH"
    exit 1
  fi
elif [[ -n "$TOMCAT_CONTEXT_PATH" && ! "$TOMCAT_CONTEXT_PATH" =~ ^[[:alnum:]_.-]+$ ]]; then
  echo "ERROR: Invalid TOMCAT_CONTEXT_PATH = $TOMCAT_CONTEXT_PATH (alphanumeric _ . -)"
  exit 1
fi

# update SEARCH_ENGINE_TYPE in applicationSetup.n3
function_update_search_engine_type() {
  local file="$VIVO_HOME/config/applicationSetup.n3"
  local engine="$SEARCH_ENGINE_TYPE"
  local -a sed_args
  local -a elastic_sed_args
  local -a open_sed_args

  # Set to Solr
  sed_args=(
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*:wraps[[:blank:]]+):elasticSearchEngine([[:blank:]]+[.])$|\1:solrSearchEngine\2|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*):elasticSearchEngine([[:blank:]]*)(.*)$|\1:solrSearchEngine\2\3|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*a[[:blank:]]+)vitroWebapp:searchengine[.]elastic[.]ElasticSearchEngine(.*)$|\1vitroWebapp:searchengine.solr.SolrSearchEngine\2|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*:wraps[[:blank:]]+):openSearchEngine([[:blank:]]+[.])$|\1:solrSearchEngine\2|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*):openSearchEngine([[:blank:]]*)(.*)$|\1:solrSearchEngine\2\3|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*a[[:blank:]]+)vitroWebapp:searchengine[.]open[.]OpenSearchEngine(.*)$|\1vitroWebapp:searchengine.solr.SolrSearchEngine\2|'
  )

  # ElasticSearch
  elastic_sed_args=(
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*:wraps[[:blank:]]+):solrSearchEngine([[:blank:]]+[.])$|\1:elasticSearchEngine\2|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*):solrSearchEngine([[:blank:]]*)(.*)$|\1:elasticSearchEngine\2\3|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*a[[:blank:]]+)vitroWebapp:searchengine[.]solr[.]SolrSearchEngine(.*)$|\1vitroWebapp:searchengine.elastic.ElasticSearchEngine\2|'
  )

  # OpenSearch
  open_sed_args=(
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*:wraps[[:blank:]]+):solrSearchEngine([[:blank:]]+[.])$|\1:openSearchEngine\2|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*):solrSearchEngine([[:blank:]]*)(.*)$|\1:openSearchEngine\2\3|'
    -e '/^[[:blank:]]*#/!s|^([[:blank:]]*a[[:blank:]]+)vitroWebapp:searchengine[.]solr[.]SolrSearchEngine(.*)$|\1vitroWebapp:searchengine.open.OpenSearchEngine\2|'
  )

  # Append the search-engine-specific conversions
  case "$engine" in
    elasticsearch) sed_args+=("${elastic_sed_args[@]}") ;;
    opensearch)    sed_args+=("${open_sed_args[@]}") ;;
  esac

  if ! sed -E -i.bak "${sed_args[@]}" "$file"; then
    echo "ERROR: Could not update $file SEARCH_ENGINE_TYPE = $engine"
    return 1
  fi

  echo "Successfully updated $file SEARCH_ENGINE_TYPE = $engine"

  return 0
}
if [[ -n "${SEARCH_ENGINE_TYPE:-}" ]]; then
  if [[ ! "$SEARCH_ENGINE_TYPE" =~ ^(solr|elasticsearch|opensearch)$ ]]; then
    echo "ERROR: Invalid SEARCH_ENGINE_TYPE = $SEARCH_ENGINE_TYPE (must be solr, elasticsearch, or opensearch)"
  else
    echo "Configuring $VIVO_HOME/config/applicationSetup.n3 SEARCH_ENGINE_TYPE = $SEARCH_ENGINE_TYPE"
    if ! function_update_search_engine_type; then
      echo "ERROR: $VIVO_HOME/config/applicationSetup.n3 SEARCH_ENGINE_TYPE = $SEARCH_ENGINE_TYPE could not be updated"
    fi
  fi
else
  echo "Using existing SEARCH_ENGINE_TYPE"
fi

# update properties in runtime.properties
declare -A ENV_VARS_RUNTIME_PROPERTIES=(
  [SEARCH_ENGINE_URL]=vitro.local.solr.url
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
function_update_runtime_properties() {
  local env_name property value
  local property_regex value_escaped value_log
  local -a sed_args=() 
  local -A update_list
  
  # prepare property value pairs
  for env_name in "${!ENV_VARS_RUNTIME_PROPERTIES[@]}"; do
    property=${ENV_VARS_RUNTIME_PROPERTIES["$env_name"]}
    value=${!env_name:-}
    value_log="$value"
    [[ "$env_name" == *PASSWORD* ]] && value_log="***MASKED***"

    if [[ -z "$value" ]]; then
      echo "Using existing $env_name: $property"
    elif [[ "$env_name" == "LANGUAGE_FILTER_ENABLED" || "$value" = "FORCE_LOCALE" ]]; then
      if [[ "$value" = "true" || "$value" == "false" ]]; then
        echo "Setting $env_name in runtime.properties $property = $value_log"
        update_list["$property"]="$value"
      else
        echo "ERROR: Invalid $env_name = $value_log ($env_name: true/false)"
      fi
    elif [[ "$env_name" == SEARCH_ENGINE_URL ]]; then
      search_engine_url_property="vitro.local.solr.url"
      if [[ "$SEARCH_ENGINE_TYPE" == "elasticsearch" || "$SEARCH_ENGINE_TYPE" == "opensearch" ]]; then
        search_engine_url_property="vitro.local.searchengine.url"
      fi
      echo "Setting $env_name in runtime.properties $search_engine_url_property = $value_log"
      update_list["$search_engine_url_property"]="$value"
    else
      echo "Setting runtime.properties $property = $value_log"
      update_list["$property"]="$value"
    fi
  done

  # prepare sed replacements
  for property in "${!update_list[@]}"; do
    value="${update_list[$property]}"

    # Skip if value is empty
    [ -z "$value" ] && continue

    # Escape the property for use as a regular expression.
    property_regex=${property//\\/\\\\}
    property_regex=${property_regex//./\\.}
    property_regex=${property_regex//\[/\\[}
    property_regex=${property_regex//\]/\\]}
    property_regex=${property_regex//\*/\\*}
    property_regex=${property_regex//\^/\\^}
    property_regex=${property_regex//\$/\\$}

    # Escape replacement characters for sed's | delimiter.
    value_escaped=${value//\\/\\\\}
    value_escaped=${value_escaped//&/\\&}
    value_escaped=${value_escaped//|/\\|}

    # Match optional whitespace and comment markers before the property.
    sed_args+=(
      -e "s|^([[:space:]]*)[#[:space:]]*${property_regex}[[:space:]]*=[[:space:]]*.*$|\1${property} = ${value_escaped}|"
    )
  done

  # Return if nothing to update
  if ((${#sed_args[@]} == 0)); then
    return 0
  fi

  # Do the actual update to of the file
  if ! sed -E -i.bak "${sed_args[@]}" "$VIVO_HOME/config/runtime.properties"; then
    echo "ERROR: Failed to update $VIVO_HOME/config/runtime.properties"
    return 1
  fi

  echo "Successfully updated $VIVO_HOME/config/runtime.properties"

  return 0
}
function_update_runtime_properties

catalina.sh run
