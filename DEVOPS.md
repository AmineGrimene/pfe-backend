# CRA backend delivery

Spring Boot 4.1.2 targets Java 17. The Maven wrapper downloads Maven 3.10.0.
The API and monitoring routes share port 8081. Run commands from the repo root
in PowerShell with Docker Desktop in Linux container mode.

## Database and runtime

Use a provisioned PostgreSQL database matching the entities. Hibernate validates
the schema at startup. The tracked scripts in docs/sql start at V004 and end at
V010. Obtain the existing baseline and verify migration history with the database
owner. These files alone do not bootstrap an empty database. Neither Docker nor
Jenkins runs migrations. Never use demo exports or production data for CI.

Create a private file outside the checkout at `$HOME/cra-runtime.env` with one
raw KEY=value per line, no quotes or comments. Restrict access to your account.
Use exactly these four keys so Kubernetes can import the same file.

| Key | Value |
| --- | --- |
| DB_USERNAME | PostgreSQL application role |
| DB_PASSWORD | Its password |
| JWT_SECRET | Existing standard Base64 HS256 key, at least 32 random bytes decoded |
| METRICS_TOKEN | Independent high-entropy token, e.g. generated with openssl rand -hex 32 |

Keep the JWT key and issuer consistent to preserve existing tokens. Missing or
blank METRICS_TOKEN disables scraping. Never give Prometheus the signing key.

DB_URL defaults to jdbc:postgresql://localhost:5432/demopfe outside containers.
For Docker Desktop use host.docker.internal or a reachable database DNS name.
Verify PostgreSQL listening address, firewall and pg_hba access for the specific
client network. JWT_ISSUER defaults to demopfe, JWT_TTL_SECONDS to 900 and
CORS_ALLOWED_ORIGINS to http://localhost:4200 (comma-separated origins).
CRA_PROFILE_PHOTOS_DIR must be writable and absolute. The image sets /data/photos.
Volumes start empty. Copy existing photos separately if required.

## Build and run locally

```powershell
.\mvnw.cmd -B -ntp -DskipTests package
docker build -t demopfe-backend:local .
docker image inspect demopfe-backend:local --format '{{.Config.User}}'
docker run --name cra-local --rm -p 127.0.0.1:8081:8081 --env-file "$HOME/cra-runtime.env" -e DB_URL=jdbc:postgresql://host.docker.internal:5432/demopfe -v cra-photos:/data/photos demopfe-backend:local
```

Expect a repackaged target/demopfe-*.jar and image user 10001:10001.
The image uses BuildKit, the wrapper and a Maven cache. Only allowlisted
source and resources enter the build. Update .dockerignore for new resources.
Use a second terminal for checks. Stop with `docker stop cra-local` before
using the same port for Kubernetes.

## Docker Desktop Kubernetes

Enable Kubernetes and verify the docker-desktop context and default storage class.
Review k8s/configmap.yaml for your endpoints. Use a unique published tag in
place of the local image if the cluster cannot see Docker Desktop's local image.
For private images configure a namespace pull secret on the default service
account before deployment. The Jenkins push credential is separate.

```powershell
function Invoke-CraKubectl { kubectl --context docker-desktop -n cra @args }
kubectl --context docker-desktop get nodes
kubectl --context docker-desktop get storageclass
kubectl --context docker-desktop create namespace cra
Invoke-CraKubectl create secret generic demopfe-secrets --from-env-file="$HOME/cra-runtime.env"
Invoke-CraKubectl apply -f k8s/configmap.yaml -f k8s/photos.yaml -f k8s/service.yaml
$image = 'demopfe-backend:local'
Invoke-CraKubectl set image --local -f k8s/deployment.yaml backend=$image -o yaml | Invoke-CraKubectl apply -f -
Invoke-CraKubectl rollout status deployment/demopfe-backend --timeout=5m
Invoke-CraKubectl get pods,pvc,svc
Invoke-CraKubectl port-forward service/demopfe-backend 8081:8081
```

Create namespace and secret once. Never apply the entire k8s directory or
edit the tracked secret template. Rotate secrets through your secret manager
and restart the deployment after environment changes. Expect a Bound PVC
and a Ready pod. Check pod events and logs for storage, image or DB failures.
The single replica uses Recreate for its photo volume, so upgrades cause downtime.
Use a new tag for each rebuild. Reapply a known good tag for manual rollback.

## Monitoring and access checks

```powershell
curl.exe -i http://localhost:8081/actuator/health/liveness
curl.exe -i http://localhost:8081/actuator/health/readiness
curl.exe -i http://localhost:8081/actuator/prometheus
curl.exe -i http://localhost:8081/actuator/env
curl.exe -i http://localhost:8081/api/leaves/me
$token = (Get-Content "$HOME/cra-runtime.env" | Where-Object { $_ -like 'METRICS_TOKEN=*' }) -replace '^METRICS_TOKEN=', ''
(Invoke-WebRequest -UseBasicParsing http://localhost:8081/actuator/prometheus -Headers @{Authorization="Bearer $token"}).StatusCode
Remove-Variable token
```

Expect status-only UP responses when healthy. Readiness includes PostgreSQL,
liveness does not. Anonymous metrics and env must be denied, the protected
API should return 401 and authorized scraping 200. Repeat the normal Postman
login and protected request with an application JWT. Keep /actuator off public
ingress. Use TLS across untrusted networks.

Install Prometheus and Grafana separately. For in-cluster Prometheus mount
only the metrics token as a read-only file at the path below. For a different
namespace provision a separate token-only Secret there. Add this job under
scrape_configs and reload Prometheus.

```yaml
- job_name: demopfe
  metrics_path: /actuator/prometheus
  authorization:
    type: Bearer
    credentials_file: /etc/prometheus/secrets/cra/token
  static_configs:
    - targets: ['demopfe-backend.cra.svc.cluster.local:8081']
```

Verify the target is UP and query `up{job="demopfe"}` for 1. In Grafana
add the Prometheus service URL as a data source, test the connection and
graph `sum(rate(http_server_requests_seconds_count{job="demopfe"}[5m]))`
after sending requests. Configure dashboard access and alerts separately.

## Jenkins setup and validation

Create a trusted Pipeline from SCM job for GitHub main using Jenkinsfile.
Configure GitHub read credentials in SCM if private and a webhook or polling.
Restrict job configuration, build parameters and credentials to trusted users.
Do not run unreviewed forks with these credentials or Docker daemon access.
Use a dedicated Linux agent with Git, JDK 17 or 21, POSIX sh, mktemp,
curl or wget, unzip and Maven Central access. No system Maven required.
Install Declarative Pipeline, Git, Credentials Binding, JUnit and SonarQube
Scanner for Jenkins plugins. Image stages require Docker CLI and a reachable
BuildKit daemon. Deployment requires kubectl and network access to the
Docker Desktop API server. A kubeconfig pointing to localhost on another
machine will not work.

| Jenkins ID | Type and purpose |
| --- | --- |
| cra-test-db-url | Secret text, isolated CI JDBC URL |
| cra-test-db | Username/password for the prepared CI schema |
| cra-test-jwt | Secret text, test-only Base64 key |
| cra-sonar | Secret text, configure on Jenkins SonarQube server named SonarQube |
| cra-nexus-url | Secret text, HTTPS URL of the hosted Maven snapshots repository |
| cra-nexus-settings | Secret file, Maven settings.xml with server id cra-snapshots and deployment credentials |
| cra-dockerhub | Username/password with Docker Hub username and write access token |
| cra-kubeconfig | Secret file with docker-desktop context and namespace-scoped permissions |

Provision the runtime Secret separately before Jenkins deployment. Grant the
deployer access to manage this Deployment, Service, PVC and ConfigMap, watch
rollouts and get the named runtime Secret. Keep runtime values out of builds.

1. Checkout and Build run by default. Compare the checked-out revision with
   GitHub and check for the executable JAR.
2. Test always runs the single SpringBootTest contextLoads against the CI
   schema. Verify the JUnit report. This checks startup, not feature coverage.
3. Enable RUN_SONAR after configuring project demopfe-backend and a SonarQube
   webhook to https://YOUR_JENKINS/sonarqube-webhook/ including the final slash.
   Check the analysis revision and passing gate before publication. A failed
   gate or ten-minute timeout stops the run. No coverage report is generated.
4. Enable PUBLISH_NEXUS and verify com.esprit:demopfe:0.0.1-SNAPSHOT JAR
   and POM in Nexus. The existing Maven version remains unchanged.
5. Set DOCKERHUB_USERNAME and BUILD_IMAGE. Inspect the local image tagged
   with short commit and build number. Docker rebuilds from the same sources.
6. Enable PUSH_IMAGE too after creating the demopfe-backend repository.
   Verify the tag and digest in Docker Hub.
7. Enable DEPLOY together with both image flags. Check rollout status, the
   running image, probes and Prometheus. The agent applies the tracked ConfigMap,
   so set the intended DB_URL before enabling deployment.

All optional flags default to false. Enable RUN_SONAR on release jobs to
enforce the gate. Jenkins, registries, cluster and monitoring services are
external prerequisites and are not installed by this repository.
